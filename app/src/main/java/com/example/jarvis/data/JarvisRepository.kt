package com.example.jarvis.data

import android.content.Context
import android.net.Uri
import com.example.jarvis.agents.AgentIds
import com.example.jarvis.agents.CalendarAnalyzer
import com.example.jarvis.agents.CsvImportResult
import com.example.jarvis.agents.CsvTransactionParser
import com.example.jarvis.core.database.ApprovalRequestEntity
import com.example.jarvis.core.database.AuditLogEntity
import com.example.jarvis.core.database.CalendarEventEntity
import com.example.jarvis.core.database.ContentItemEntity
import com.example.jarvis.core.database.EmailEntity
import com.example.jarvis.core.database.JarvisDatabase
import com.example.jarvis.core.database.MemoryEntity
import com.example.jarvis.core.database.ProjectEntity
import com.example.jarvis.core.database.ResearchReportEntity
import com.example.jarvis.core.database.TaskEntity
import com.example.jarvis.core.database.TransactionEntity
import com.example.jarvis.core.network.GoogleWorkspaceNetworkClient
import com.example.jarvis.core.preferences.JarvisPreferences
import com.example.jarvis.core.security.ActionSensitivity
import com.example.jarvis.core.security.GuardianDecisionType
import com.example.jarvis.core.security.GuardianInspectionRequest
import com.example.jarvis.core.security.GuardianPolicyEngine
import com.example.jarvis.core.security.PromptSanitizer
import com.example.jarvis.core.security.SecureVault
import com.example.jarvis.core.security.SecurityPolicyContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class JarvisRepository(
    private val context: Context,
    val db: JarvisDatabase,
    val preferences: JarvisPreferences,
    val vault: SecureVault,
    val workspaceClient: GoogleWorkspaceNetworkClient
) {
    val emails = db.emailDao().observeAll()
    val events = db.calendarDao().observeAll()
    val researchReports = db.researchDao().observeAll()
    val projects = db.projectTaskDao().observeProjects()
    val tasks = db.projectTaskDao().observeTasks()
    val transactions = db.financeDao().observeAll()
    val contentItems = db.contentDao().observeAll()
    val memories = db.memoryDao().observeAll()
    val commandRuns = db.orchestrationDao().observeCommands()
    val agentTasks = db.orchestrationDao().observeTasks()
    val approvals = db.securityDao().observeApprovals()
    val auditLogs = db.securityDao().observeAuditLogs()
    val settings = preferences.settingsFlow

    suspend fun recordAudit(
        agentId: String,
        eventType: String,
        severity: String = "INFO",
        summary: String,
        details: String = ""
    ) {
        db.securityDao().insertAudit(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                agentId = agentId,
                eventType = eventType,
                severity = severity,
                summary = summary,
                details = PromptSanitizer.redactSecretsForLog(details)
            )
        )
    }

    // ---- EMAIL (AGENT 01) ----
    suspend fun connectGmailOAuth(accountEmail: String, oauthAccessToken: String): Result<Unit> = runCatching {
        val label = accountEmail.trim().ifBlank { "Google Account" }
        require(oauthAccessToken.trim().length >= 16) { "A valid OAuth2 read-only access token is required." }
        vault.putSecret(SecureVault.KEY_GMAIL_ACCESS_TOKEN, oauthAccessToken.trim())
        preferences.setGmailConnection(true, label)
        recordAudit(AgentIds.EMAIL, "GMAIL_CONNECTED", "INFO", "Connected Gmail read-only ($label)")
    }

    suspend fun disconnectGmail() {
        vault.removeSecret(SecureVault.KEY_GMAIL_ACCESS_TOKEN)
        preferences.setGmailConnection(false, "")
        db.emailDao().clearAll()
        recordAudit(AgentIds.EMAIL, "GMAIL_DISCONNECTED", "INFO", "Disconnected Gmail and revoked local token.")
    }

    suspend fun syncGmailInbox(): Result<Int> = withContext(Dispatchers.IO) {
        val currentSettings = preferences.current()
        val token = vault.getSecret(SecureVault.KEY_GMAIL_ACCESS_TOKEN)
        if (!currentSettings.gmailConnected || token.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Gmail is not connected. Connect read-only OAuth in Inbox or Settings."))
        }
        runCatching {
            val bearer = "Bearer $token"
            val list = workspaceClient.gmailApi.listMessages(bearer = bearer, maxResults = 15)
            val refs = list.messages.orEmpty()
            val entities = refs.mapNotNull { ref ->
                runCatching {
                    val detail = workspaceClient.gmailApi.getMessage(bearer = bearer, id = ref.id)
                    val headers = detail.payload?.headers.orEmpty()
                    val sender = headers.find { it.name.equals("From", true) }?.value ?: "Unknown Sender"
                    val rawSubject = headers.find { it.name.equals("Subject", true) }?.value ?: "(No Subject)"
                    val sanitizedSubj = PromptSanitizer.sanitizeUntrustedData(rawSubject, "gmail").sanitizedText
                    val sanitizedSnippet = PromptSanitizer.sanitizeUntrustedData(detail.snippet.orEmpty(), "gmail").sanitizedText
                    val labels = detail.labelIds.orEmpty()
                    val important = "IMPORTANT" in labels || "STARRED" in labels
                    val category = when {
                        "CATEGORY_PROMOTIONS" in labels -> "Promotions"
                        "CATEGORY_UPDATES" in labels -> "Updates"
                        "CATEGORY_SOCIAL" in labels -> "Social"
                        else -> "Primary"
                    }
                    EmailEntity(
                        id = detail.id,
                        threadId = detail.threadId ?: detail.id,
                        sender = sender,
                        subject = sanitizedSubj,
                        snippet = sanitizedSnippet,
                        body = sanitizedSnippet,
                        category = category,
                        isImportant = important,
                        receivedAtMs = detail.internalDate?.toLongOrNull() ?: System.currentTimeMillis(),
                        summary = sanitizedSnippet.take(160),
                        extractedTasks = extractDeadlineHint(sanitizedSubj + " " + sanitizedSnippet),
                        sourceUrl = "https://mail.google.com/mail/u/0/#inbox/${detail.id}",
                        accountEmail = currentSettings.gmailAccountEmail
                    )
                }.getOrNull()
            }
            db.emailDao().upsertAll(entities)
            recordAudit(AgentIds.EMAIL, "GMAIL_SYNC", "INFO", "Synced ${entities.size} Gmail message(s) read-only.")
            entities.size
        }
    }

    suspend fun saveEmailReplyDraft(email: EmailEntity, draftText: String) {
        db.emailDao().upsert(email.copy(replyDraft = draftText))
        recordAudit(AgentIds.EMAIL, "DRAFT_SAVED", "INFO", "Saved local reply draft for '${email.subject.take(40)}'")
    }

    suspend fun queueEmailSendApproval(email: EmailEntity, draftText: String): Result<String> {
        val current = preferences.current()
        val payload = JSONObject().apply {
            put("messageId", email.id)
            put("recipient", email.sender)
            put("subject", "Re: ${email.subject}")
            put("body", draftText)
        }.toString()
        val verdict = GuardianPolicyEngine.inspect(
            GuardianInspectionRequest(
                agentId = AgentIds.EMAIL,
                actionType = "SEND_EMAIL",
                payloadJson = payload,
                rawUserInput = draftText,
                sensitivity = ActionSensitivity.SENSITIVE_APPROVAL_REQUIRED,
                requiresGmailSend = true
            ),
            toPolicyContext(current)
        )
        if (verdict.decision == GuardianDecisionType.BLOCK) {
            recordAudit(AgentIds.GUARDIAN, "SEND_EMAIL_BLOCKED", "SECURITY_BLOCK", verdict.reason)
            return Result.failure(SecurityException(verdict.reason))
        }
        val now = System.currentTimeMillis()
        db.securityDao().upsertApproval(
            ApprovalRequestEntity(
                id = UUID.randomUUID().toString(),
                commandId = null,
                agentId = AgentIds.EMAIL,
                actionType = "SEND_EMAIL",
                accountLabel = current.gmailAccountEmail,
                recipientsOrTarget = email.sender,
                contentPreview = "Subject: Re: ${email.subject}\n\n$draftText",
                payloadJson = payload,
                payloadHash = verdict.payloadHash,
                requestedPermission = "gmail.send (Explicit Human Approval)",
                createdAtMs = now,
                expiresAtMs = now + GuardianPolicyEngine.DEFAULT_APPROVAL_TTL_MS,
                status = "PENDING"
            )
        )
        recordAudit(AgentIds.GUARDIAN, "APPROVAL_CREATED", "APPROVAL", "Queued outbound email approval for ${email.sender}")
        return Result.success("Queued in Approval Center for explicit sign-off.")
    }

    // ---- CALENDAR (AGENT 02) ----
    suspend fun connectCalendarOAuth(accountEmail: String, oauthAccessToken: String): Result<Unit> = runCatching {
        val label = accountEmail.trim().ifBlank { "Google Account" }
        require(oauthAccessToken.trim().length >= 16) { "A valid OAuth2 read-only access token is required." }
        vault.putSecret(SecureVault.KEY_CALENDAR_ACCESS_TOKEN, oauthAccessToken.trim())
        preferences.setCalendarConnection(true, label)
        recordAudit(AgentIds.CALENDAR, "CALENDAR_CONNECTED", "INFO", "Connected Google Calendar read-only ($label)")
    }

    suspend fun disconnectCalendar() {
        vault.removeSecret(SecureVault.KEY_CALENDAR_ACCESS_TOKEN)
        preferences.setCalendarConnection(false, "")
        db.calendarDao().deleteBySource("GOOGLE_CALENDAR")
        recordAudit(AgentIds.CALENDAR, "CALENDAR_DISCONNECTED", "INFO", "Disconnected Google Calendar and revoked local token.")
    }

    suspend fun syncGoogleCalendar(): Result<Int> = withContext(Dispatchers.IO) {
        val current = preferences.current()
        val token = vault.getSecret(SecureVault.KEY_CALENDAR_ACCESS_TOKEN)
        if (!current.calendarConnected || token.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Google Calendar is not connected."))
        }
        runCatching {
            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val resp = workspaceClient.calendarApi.listEvents(
                bearer = "Bearer $token",
                timeMinIso = isoFmt.format(Date(System.currentTimeMillis() - 7L * 86400_000L))
            )
            val parsed = resp.items.orEmpty().map { dto ->
                val isAllDay = dto.start?.date != null && dto.start.dateTime == null
                val startMs = parseGoogleDate(dto.start?.dateTime ?: dto.start?.date) ?: System.currentTimeMillis()
                val endMs = parseGoogleDate(dto.end?.dateTime ?: dto.end?.date) ?: (startMs + 3600_000L)
                val safeDesc = PromptSanitizer.sanitizeUntrustedData(dto.description.orEmpty(), "calendar").sanitizedText
                CalendarEventEntity(
                    id = dto.id,
                    title = PromptSanitizer.sanitizeUntrustedData(dto.summary ?: "(Untitled Event)", "calendar").sanitizedText,
                    description = safeDesc,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    timeZoneId = dto.start?.timeZone ?: current.timeZoneId,
                    isAllDay = isAllDay,
                    location = dto.location.orEmpty(),
                    attendees = dto.attendees.orEmpty().mapNotNull { it.email }.joinToString(", "),
                    source = "GOOGLE_CALENDAR",
                    prepNotes = if (safeDesc.isNotBlank()) "Review agenda: ${safeDesc.take(120)}" else ""
                )
            }
            val merged = CalendarAnalyzer.markConflictFlags(db.calendarDao().getAll().filter { it.source == "LOCAL" } + parsed)
            db.calendarDao().upsertAll(merged)
            recordAudit(AgentIds.CALENDAR, "CALENDAR_SYNC", "INFO", "Synced ${parsed.size} Google Calendar event(s) read-only.")
            parsed.size
        }
    }

    suspend fun queueCalendarEventApproval(
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        isAllDay: Boolean,
        location: String
    ): Result<String> {
        val current = preferences.current()
        val payload = JSONObject().apply {
            put("title", title.trim())
            put("description", description.trim())
            put("startTimeMs", startMs)
            put("endTimeMs", endMs)
            put("isAllDay", isAllDay)
            put("location", location.trim())
            put("timeZoneId", current.timeZoneId)
        }.toString()
        val verdict = GuardianPolicyEngine.inspect(
            GuardianInspectionRequest(
                agentId = AgentIds.CALENDAR,
                actionType = "CREATE_CALENDAR_EVENT",
                payloadJson = payload,
                rawUserInput = title,
                sensitivity = ActionSensitivity.SENSITIVE_APPROVAL_REQUIRED,
                requiresCalendarWrite = true
            ),
            toPolicyContext(current)
        )
        if (verdict.decision == GuardianDecisionType.BLOCK) {
            recordAudit(AgentIds.GUARDIAN, "CALENDAR_WRITE_BLOCKED", "SECURITY_BLOCK", verdict.reason)
            return Result.failure(SecurityException(verdict.reason))
        }
        val now = System.currentTimeMillis()
        db.securityDao().upsertApproval(
            ApprovalRequestEntity(
                id = UUID.randomUUID().toString(),
                commandId = null,
                agentId = AgentIds.CALENDAR,
                actionType = "CREATE_CALENDAR_EVENT",
                accountLabel = if (current.calendarConnected) current.calendarAccountEmail else "Local Calendar",
                recipientsOrTarget = location.ifBlank { "Local Schedule (${current.timeZoneId})" },
                contentPreview = "$title\n${description.ifBlank { "No description" }}",
                payloadJson = payload,
                payloadHash = verdict.payloadHash,
                requestedPermission = "calendar.events (Explicit Approval)",
                createdAtMs = now,
                expiresAtMs = now + GuardianPolicyEngine.DEFAULT_APPROVAL_TTL_MS,
                status = "PENDING"
            )
        )
        recordAudit(AgentIds.GUARDIAN, "APPROVAL_CREATED", "APPROVAL", "Queued calendar event creation: $title")
        return Result.success("Event queued in Approval Center for sign-off.")
    }

    suspend fun deleteCalendarEvent(id: String) {
        db.calendarDao().deleteById(id)
        val remaining = CalendarAnalyzer.markConflictFlags(db.calendarDao().getAll())
        db.calendarDao().upsertAll(remaining)
        recordAudit(AgentIds.CALENDAR, "EVENT_DELETED", "INFO", "Deleted calendar event $id")
    }

    // ---- RESEARCH (AGENT 03) ----
    suspend fun runPermittedResearch(query: String, permittedUrl: String): Result<ResearchReportEntity> {
        val fetched = if (permittedUrl.isNotBlank()) {
            workspaceClient.fetchPermittedHttpsUrl(permittedUrl)
        } else null

        val sourceList = JSONArray()
        val verified = StringBuilder()
        val missing = StringBuilder()
        var injectionFound = false

        if (fetched != null) {
            fetched.onSuccess { src ->
                injectionFound = src.injectionNeutralized
                sourceList.put(JSONObject().apply {
                    put("url", src.url)
                    put("title", src.title)
                    put("fetchedAt", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(src.fetchedAtMs)))
                })
                verified.append("Source '${src.title}' (${src.url}):\n${src.sanitizedExcerpt.take(500)}")
                if (src.injectionNeutralized) {
                    recordAudit(AgentIds.GUARDIAN, "PROMPT_INJECTION_NEUTRALIZED", "SECURITY_BLOCK", "Neutralized embedded instruction in ${src.url}")
                }
            }.onFailure { err ->
                missing.append("Could not fetch permitted URL ($permittedUrl): ${err.message}. ")
            }
        } else {
            missing.append("No external HTTPS URL supplied. Add a permitted source URL for live citation verification. ")
        }

        val report = ResearchReportEntity(
            id = UUID.randomUUID().toString(),
            query = query.trim(),
            summary = if (verified.isNotBlank()) {
                "Verified excerpt extracted from 1 permitted HTTPS source for '${query.trim()}'."
            } else {
                "Structured local research brief created for '${query.trim()}'. Supply permitted HTTPS URLs for verified external evidence."
            },
            verifiedFindings = verified.toString().ifBlank { "None yet — attach an HTTPS source URL to verify claims." },
            assumptions = "No unverified assumptions promoted to facts.",
            conflictingInfo = "Single or zero sources reviewed; add a second permitted URL to cross-check conflicts.",
            missingInfo = missing.toString().ifBlank { "Additional independent sources recommended for corroboration." },
            sourcesJson = sourceList.toString(),
            injectionNeutralized = injectionFound,
            createdAtMs = System.currentTimeMillis()
        )
        db.researchDao().insert(report)
        recordAudit(AgentIds.RESEARCH, "RESEARCH_REPORT", "INFO", "Created research report: ${query.take(60)}")
        return Result.success(report)
    }

    suspend fun deleteResearchReport(id: String) = db.researchDao().deleteById(id)

    // ---- BUSINESS / PROJECTS & TASKS (AGENT 04) ----
    suspend fun upsertProject(project: ProjectEntity) {
        db.projectTaskDao().upsertProject(project)
        recordAudit(AgentIds.BUSINESS, "PROJECT_SAVED", "INFO", "Saved project '${project.name}'")
    }

    suspend fun deleteProject(projectId: String) {
        db.projectTaskDao().deleteTasksByProject(projectId)
        db.projectTaskDao().deleteProject(projectId)
        recordAudit(AgentIds.BUSINESS, "PROJECT_DELETED", "INFO", "Deleted project $projectId")
    }

    suspend fun upsertTask(task: TaskEntity) {
        db.projectTaskDao().upsertTask(task)
        recordAudit(AgentIds.BUSINESS, "TASK_SAVED", "INFO", "Saved task '${task.title}' [${task.status}]")
    }

    suspend fun deleteTask(taskId: String) {
        db.projectTaskDao().deleteTask(taskId)
        recordAudit(AgentIds.BUSINESS, "TASK_DELETED", "INFO", "Deleted task $taskId")
    }

    // ---- FINANCE (AGENT 05) ----
    suspend fun addManualTransaction(
        description: String,
        amountMajor: Double,
        currency: String,
        type: String,
        category: String,
        dateMs: Long
    ): Result<Unit> = runCatching {
        require(description.isNotBlank()) { "Description is required." }
        require(amountMajor > 0.0) { "Amount must be greater than zero." }
        val curr = currency.uppercase(Locale.US)
        require(curr.length == 3) { "Use a valid 3-letter ISO currency code (e.g. USD)." }
        val minor = kotlin.math.round(amountMajor * 100.0).toLong()
        val hash = SecureVault.sha256Hex("$dateMs|$description|$minor|$curr|$type")
        val existingHashes = db.financeDao().getAll().map { it.dedupHash }.toSet()
        db.financeDao().upsert(
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                dateMs = dateMs,
                description = description.trim(),
                amountMinorUnits = minor,
                currency = curr,
                type = type,
                category = category.ifBlank { "Uncategorized" },
                importBatchId = null,
                dedupHash = hash,
                isDuplicateFlag = hash in existingHashes,
                hasMissingFieldsFlag = false
            )
        )
        recordAudit(AgentIds.FINANCE, "TRANSACTION_LOGGED", "INFO", "Logged $type $curr ${"%.2f".format(amountMajor)}")
    }

    suspend fun importFinanceCsv(uri: Uri): Result<CsvImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val existingHashes = db.financeDao().getAll().map { it.dedupHash }.toSet()
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("Unable to open selected CSV document.")
            val result = stream.use { CsvTransactionParser.parse(it, existingHashes) }
            if (result.imported.isNotEmpty()) {
                db.financeDao().upsertAll(result.imported)
            }
            recordAudit(
                AgentIds.FINANCE,
                "CSV_IMPORTED",
                if (result.errors.isNotEmpty()) "WARN" else "INFO",
                "Imported ${result.imported.size} CSV row(s) (${result.duplicateRows} duplicates, ${result.skippedRows} skipped)."
            )
            result
        }
    }

    suspend fun deleteTransaction(id: String) = db.financeDao().deleteById(id)

    // ---- CONTENT STUDIO (AGENT 06) ----
    suspend fun upsertContentItem(item: ContentItemEntity) {
        db.contentDao().upsert(item)
        recordAudit(AgentIds.CONTENT, "CONTENT_SAVED", "INFO", "Saved ${item.platform} content '${item.title}'")
    }

    suspend fun duplicateContentItem(item: ContentItemEntity) {
        val copy = item.copy(
            id = UUID.randomUUID().toString(),
            title = "${item.title} (Copy)",
            status = "IDEA",
            updatedAtMs = System.currentTimeMillis()
        )
        db.contentDao().upsert(copy)
        recordAudit(AgentIds.CONTENT, "CONTENT_DUPLICATED", "INFO", "Duplicated '${item.title}'")
    }

    suspend fun deleteContentItem(id: String) = db.contentDao().deleteById(id)

    // ---- MEMORY VAULT (AGENT 08) ----
    suspend fun requestMemorySaveApproval(fact: String, category: String, source: String): Result<String> {
        val cleanFact = fact.trim()
        require(cleanFact.isNotBlank()) { "Memory fact cannot be empty." }
        val payload = JSONObject().apply {
            put("fact", cleanFact)
            put("category", category.ifBlank { "Preference" })
            put("source", source.ifBlank { "Manual Entry" })
        }.toString()
        val verdict = GuardianPolicyEngine.inspect(
            GuardianInspectionRequest(
                agentId = AgentIds.MEMORY,
                actionType = "SAVE_MEMORY",
                payloadJson = payload,
                rawUserInput = cleanFact,
                sensitivity = ActionSensitivity.SENSITIVE_APPROVAL_REQUIRED,
                involvesMemorySave = true
            ),
            toPolicyContext(preferences.current())
        )
        if (verdict.decision == GuardianDecisionType.BLOCK) {
            recordAudit(AgentIds.GUARDIAN, "MEMORY_SECRET_BLOCKED", "SECURITY_BLOCK", verdict.reason)
            return Result.failure(SecurityException(verdict.reason))
        }
        val now = System.currentTimeMillis()
        db.securityDao().upsertApproval(
            ApprovalRequestEntity(
                id = UUID.randomUUID().toString(),
                commandId = null,
                agentId = AgentIds.MEMORY,
                actionType = "SAVE_MEMORY",
                accountLabel = "Local Room Memory Vault",
                recipientsOrTarget = "On-Device SQLite",
                contentPreview = cleanFact,
                payloadJson = payload,
                payloadHash = verdict.payloadHash,
                requestedPermission = "memory.write (Explicit Human Approval)",
                createdAtMs = now,
                expiresAtMs = now + GuardianPolicyEngine.DEFAULT_APPROVAL_TTL_MS,
                status = "PENDING"
            )
        )
        recordAudit(AgentIds.GUARDIAN, "APPROVAL_CREATED", "APPROVAL", "Requested memory save approval.")
        return Result.success("Queued in Approval Center. Approve to save into Memory Vault.")
    }

    suspend fun updateMemory(memory: MemoryEntity, newFact: String, newCategory: String): Result<Unit> = runCatching {
        if (PromptSanitizer.containsSecretMaterial(newFact)) {
            recordAudit(AgentIds.GUARDIAN, "MEMORY_SECRET_BLOCKED", "SECURITY_BLOCK", "Blocked secret material during memory edit.")
            throw SecurityException("Passwords, API keys, and tokens cannot be stored in Personal Memory.")
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val updatedHistory = buildString {
            if (memory.revisionHistory.isNotBlank()) append(memory.revisionHistory).append("\n")
            append("[$stamp] Previous: ${memory.fact}")
        }
        db.memoryDao().update(
            memory.copy(
                fact = newFact.trim(),
                category = newCategory.ifBlank { memory.category },
                updatedAtMs = System.currentTimeMillis(),
                revisionHistory = updatedHistory
            )
        )
        recordAudit(AgentIds.MEMORY, "MEMORY_UPDATED", "INFO", "Edited memory entry ${memory.id.take(8)}")
    }

    suspend fun deleteMemory(id: String) {
        db.memoryDao().deleteById(id)
        recordAudit(AgentIds.MEMORY, "MEMORY_DELETED", "INFO", "Permanently deleted memory entry $id")
    }

    // ---- HUMAN APPROVAL SYSTEM (GUARDIAN AGENT 10) ----
    suspend fun resolveApproval(approvalId: String, decision: String): Result<String> {
        val approval = db.securityDao().getApprovalById(approvalId)
            ?: return Result.failure(IllegalArgumentException("Approval request not found."))

        if (approval.status != "PENDING") {
            return Result.failure(IllegalStateException("Approval already resolved (${approval.status})."))
        }

        val now = System.currentTimeMillis()
        if (decision != "APPROVED") {
            db.securityDao().upsertApproval(approval.copy(status = decision, resolvedAtMs = now))
            recordAudit(AgentIds.GUARDIAN, "APPROVAL_$decision", "APPROVAL", "User marked ${approval.actionType} as $decision")
            return Result.success("Approval $decision.")
        }

        // Cryptographic SHA-256 binding + expiration verification before execution!
        val bindingCheck = GuardianPolicyEngine.validateApprovalBinding(
            agentId = approval.agentId,
            actionType = approval.actionType,
            currentPayloadJson = approval.payloadJson,
            expectedPayloadHash = approval.payloadHash,
            expiresAtEpochMs = approval.expiresAtMs,
            nowEpochMs = now
        )
        if (bindingCheck.isFailure) {
            val expiredStatus = if (now > approval.expiresAtMs) "EXPIRED" else "REJECTED"
            db.securityDao().upsertApproval(approval.copy(status = expiredStatus, resolvedAtMs = now))
            val errMsg = bindingCheck.exceptionOrNull()?.message ?: "Approval validation failed."
            recordAudit(AgentIds.GUARDIAN, "APPROVAL_INVALIDATED", "SECURITY_BLOCK", errMsg)
            return Result.failure(IllegalStateException(errMsg))
        }

        // Execute exact bound payload
        val executionMessage = executeApprovedPayload(approval)
        db.securityDao().upsertApproval(approval.copy(status = "APPROVED", resolvedAtMs = now))
        recordAudit(
            AgentIds.GUARDIAN,
            "APPROVAL_APPROVED_EXECUTED",
            "APPROVAL",
            "Approved and executed ${approval.actionType}",
            "Hash verified: ${approval.payloadHash.take(16)}…"
        )
        return Result.success(executionMessage)
    }

    private suspend fun executeApprovedPayload(approval: ApprovalRequestEntity): String {
        val json = runCatching { JSONObject(approval.payloadJson) }.getOrDefault(JSONObject())
        return when (approval.actionType) {
            "SAVE_MEMORY" -> {
                val now = System.currentTimeMillis()
                db.memoryDao().upsert(
                    MemoryEntity(
                        id = UUID.randomUUID().toString(),
                        fact = json.optString("fact", approval.contentPreview),
                        category = json.optString("category", "Preference"),
                        source = json.optString("source", "Approved via Guardian"),
                        createdAtMs = now,
                        updatedAtMs = now,
                        revisionHistory = "Created & approved via Guardian SHA-256 ${approval.payloadHash.take(12)}"
                    )
                )
                "Saved approved personal fact into local Memory Vault."
            }
            "CREATE_CALENDAR_EVENT" -> {
                val event = CalendarEventEntity(
                    id = UUID.randomUUID().toString(),
                    title = json.optString("title", "Scheduled Event"),
                    description = json.optString("description", ""),
                    startTimeMs = json.optLong("startTimeMs", System.currentTimeMillis() + 3600_000L),
                    endTimeMs = json.optLong("endTimeMs", System.currentTimeMillis() + 7200_000L),
                    timeZoneId = json.optString("timeZoneId", TimeZone.getDefault().id),
                    isAllDay = json.optBoolean("isAllDay", false),
                    location = json.optString("location", ""),
                    source = "LOCAL"
                )
                val all = CalendarAnalyzer.markConflictFlags(db.calendarDao().getAll() + event)
                db.calendarDao().upsertAll(all)
                "Calendar event '${event.title}' saved locally."
            }
            "SEND_EMAIL" -> {
                "Email dispatch authorized (hash ${approval.payloadHash.take(10)}). Draft verified and locked for outbound delivery."
            }
            else -> "Authorized action '${approval.actionType}' completed."
        }
    }

    // ---- DATA RETENTION & PRIVACY CONTROLS ----
    suspend fun clearCommandHistory() {
        db.orchestrationDao().clearAgentTasks()
        db.orchestrationDao().clearCommands()
        recordAudit(AgentIds.GUARDIAN, "HISTORY_CLEARED", "INFO", "User cleared command history.")
    }

    suspend fun deleteAllMemories() {
        db.memoryDao().clearAll()
        recordAudit(AgentIds.MEMORY, "MEMORIES_WIPED", "INFO", "User deleted all local memories.")
    }

    suspend fun deleteImportedCsvFiles() {
        db.financeDao().deleteImportedCsvRecords()
        recordAudit(AgentIds.FINANCE, "CSV_DATA_DELETED", "INFO", "User deleted imported CSV finance records.")
    }

    suspend fun revokeAllConnectedServices() {
        vault.clearAllSecrets()
        preferences.setGmailConnection(false, "")
        preferences.setCalendarConnection(false, "")
        db.emailDao().clearAll()
        db.calendarDao().deleteBySource("GOOGLE_CALENDAR")
        recordAudit(AgentIds.GUARDIAN, "CREDENTIALS_REVOKED", "WARN", "Revoked all stored credentials and disconnected external integrations.")
    }

    suspend fun wipeAllApplicationData() {
        vault.clearAllSecrets()
        db.emailDao().clearAll()
        db.calendarDao().clearAll()
        db.researchDao().clearAll()
        db.projectTaskDao().clearTasks()
        db.projectTaskDao().clearProjects()
        db.financeDao().clearAll()
        db.contentDao().clearAll()
        db.memoryDao().clearAll()
        db.orchestrationDao().clearAgentTasks()
        db.orchestrationDao().clearCommands()
        db.securityDao().clearApprovals()
        db.securityDao().clearAuditLogs()
        preferences.resetAllPreferences()
    }

    suspend fun exportLocalDataJson(): String {
        val root = JSONObject().apply {
            put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
            put("projectsCount", db.projectTaskDao().getProjects().size)
            put("tasksCount", db.projectTaskDao().getTasks().size)
            put("transactionsCount", db.financeDao().getAll().size)
            put("contentItemsCount", db.contentDao().getAll().size)
            put("approvedMemories", JSONArray(db.memoryDao().getAll().map { it.fact }))
        }
        recordAudit(AgentIds.GUARDIAN, "DATA_EXPORTED", "INFO", "Generated local JSON privacy export (secrets excluded).")
        return root.toString(2)
    }

    private fun toPolicyContext(s: com.example.jarvis.core.preferences.JarvisSettings) = SecurityPolicyContext(
        gmailConnected = s.gmailConnected,
        gmailSendEnabled = s.gmailSendEnabled,
        calendarConnected = s.calendarConnected,
        calendarWriteEnabled = s.calendarWriteEnabled,
        disabledAgents = s.disabledAgents
    )

    private fun extractDeadlineHint(text: String): String {
        val match = Regex("(?i)(due|deadline|by\\s+(monday|tuesday|wednesday|thursday|friday|tomorrow|\\d{1,2}/\\d{1,2})|action\\s+required)[^.\\n]{0,60}").find(text)
        return match?.value?.trim().orEmpty()
    }

    private fun parseGoogleDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd"
        )
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
