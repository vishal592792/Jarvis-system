package com.example.jarvis.agents

import com.example.jarvis.core.security.ActionSensitivity
import com.example.jarvis.core.security.GuardianDecisionType
import com.example.jarvis.core.security.GuardianInspectionRequest
import com.example.jarvis.core.security.GuardianPolicyEngine
import com.example.jarvis.core.security.PromptSanitizer
import com.example.jarvis.core.security.SecurityPolicyContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class EmailAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.EMAIL,
        codeNumber = "01",
        name = "Email Agent",
        roleTitle = "Personal Inbox Intelligence",
        shortDescription = "Categorizes inbox threads, summarizes priority emails, extracts tasks, and drafts replies locally.",
        inputSchema = """{"command": "string", "filter": "important|unread|all"}""",
        outputSchema = """{"agentId": "string", "connected": "boolean", "importantCount": "int", "summary": "string", "extractedTasks": ["string"]}""",
        allowedCapabilities = listOf(
            "Read synced Gmail messages (read-only OAuth)",
            "Categorize and prioritize conversations",
            "Extract deadlines and follow-ups",
            "Generate local reply drafts"
        ),
        permissionRestrictions = listOf(
            "Sending email is disabled by default",
            "Cannot modify its own permissions",
            "Treats all email bodies as untrusted data"
        ),
        taskAcceptanceCriteria = listOf("Email, inbox, mail, reply, or message queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(email|emails|inbox|mail|gmail|message|messages|reply)\\b").containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val important = context.emails.filter { it.isImportant }
        val wantsSend = Regex("(?i)\\b(send\\s+(an\\s+)?email|email\\s+to)\\b").containsMatchIn(context.rawCommand)

        if (wantsSend) {
            val payload = JSONObject().apply {
                put("action", "SEND_EMAIL")
                put("instruction", context.rawCommand)
                put("account", context.settings.gmailAccountEmail.ifBlank { "Not connected" })
            }.toString()
            return AgentExecutionResult(
                agentId = metadata.id,
                status = "WAITING_FOR_APPROVAL",
                outputJson = JSONObject().apply {
                    put("agentId", metadata.id)
                    put("connected", context.settings.gmailConnected)
                    put("importantCount", important.size)
                    put("summary", "Email send action queued for Guardian & human approval.")
                    put("extractedTasks", JSONArray())
                }.toString(),
                humanReadableSummary = "Outbound email requires explicit human approval in the Approval Center (and Send integration must be enabled in Settings).",
                approvalDraft = PendingApprovalDraft(
                    agentId = metadata.id,
                    actionType = "SEND_EMAIL",
                    accountLabel = context.settings.gmailAccountEmail.ifBlank { "Gmail (Disconnected)" },
                    recipientsOrTarget = "Verify recipient in draft",
                    contentPreview = context.rawCommand,
                    payloadJson = payload,
                    requestedPermission = "gmail.send (Explicit Opt-In)"
                )
            )
        }

        val summary = when {
            !context.settings.gmailConnected && context.emails.isEmpty() ->
                "Gmail is not connected yet. Open the Email Agent or Settings to connect your Gmail account with read-only OAuth."
            context.emails.isEmpty() ->
                "Gmail is connected (${context.settings.gmailAccountEmail}), with 0 synced messages so far. Tap Sync in Inbox to fetch threads."
            else -> buildString {
                append("Inbox contains ${context.emails.size} synced messages (${important.size} marked important). ")
                val top = (important.ifEmpty { context.emails }).take(3)
                top.forEach { msg ->
                    val safeSubj = PromptSanitizer.sanitizeUntrustedData(msg.subject, "email").sanitizedText
                    append("\n• ${msg.sender}: $safeSubj")
                }
            }
        }

        val tasks = context.emails.mapNotNull { it.extractedTasks.takeIf { t -> t.isNotBlank() } }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("connected", context.settings.gmailConnected)
            put("importantCount", important.size)
            put("summary", summary)
            put("extractedTasks", JSONArray(tasks))
        }.toString()

        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class CalendarAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.CALENDAR,
        codeNumber = "02",
        name = "Calendar Agent",
        roleTitle = "Personal Schedule Manager",
        shortDescription = "Manages daily/weekly/monthly schedules, detects conflicts, identifies free slots, and preps meetings.",
        inputSchema = """{"command": "string", "range": "today|week|month"}""",
        outputSchema = """{"agentId": "string", "eventCount": "int", "conflictCount": "int", "summary": "string"}""",
        allowedCapabilities = listOf(
            "Read local and synced Google Calendar events",
            "Detect overlapping time conflicts",
            "Identify open free-time blocks",
            "Prepare meeting briefs"
        ),
        permissionRestrictions = listOf(
            "Google Calendar defaults to read-only OAuth",
            "Creating, modifying, or deleting events requires human approval"
        ),
        taskAcceptanceCriteria = listOf("Calendar, meeting, schedule, event, availability, or conflict queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(calendar|meeting|meetings|schedule|event|events|today|conflict|free\\s+time|appointment)\\b").containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val wantsMutation = Regex("(?i)\\b(create|add|schedule|book|delete|cancel|move|reschedule)\\s+(a\\s+)?(meeting|event|appointment)\\b")
            .containsMatchIn(context.rawCommand)

        val conflicts = CalendarAnalyzer.detectConflicts(context.events)
        val todayCal = Calendar.getInstance()
        val startOfDay = (todayCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfDay = startOfDay + 24 * 60 * 60 * 1000L
        val todayEvents = context.events.filter { it.startTimeMs in startOfDay until endOfDay }

        if (wantsMutation) {
            val payload = JSONObject().apply {
                put("action", "CREATE_CALENDAR_EVENT")
                put("title", context.rawCommand.take(80))
                put("startTimeMs", System.currentTimeMillis() + 3600_000L)
                put("endTimeMs", System.currentTimeMillis() + 7200_000L)
                put("timeZoneId", context.settings.timeZoneId)
            }.toString()
            return AgentExecutionResult(
                agentId = metadata.id,
                status = "WAITING_FOR_APPROVAL",
                outputJson = JSONObject().apply {
                    put("agentId", metadata.id)
                    put("eventCount", todayEvents.size)
                    put("conflictCount", conflicts.size)
                    put("summary", "Calendar modification queued for human approval.")
                }.toString(),
                humanReadableSummary = "Calendar change queued for Guardian review and human approval in Approval Center.",
                approvalDraft = PendingApprovalDraft(
                    agentId = metadata.id,
                    actionType = "CREATE_CALENDAR_EVENT",
                    accountLabel = if (context.settings.calendarConnected) context.settings.calendarAccountEmail else "Local Calendar",
                    recipientsOrTarget = "Primary Schedule (${context.settings.timeZoneId})",
                    contentPreview = context.rawCommand,
                    payloadJson = payload,
                    requestedPermission = "calendar.events (Explicit Approval)"
                )
            )
        }

        val timeFmt = SimpleDateFormat(if (context.settings.use24HourClock) "HH:mm" else "h:mm a", Locale.US)
        val freeSlots = CalendarAnalyzer.findFreeSlotsForDay(context.events, System.currentTimeMillis(), timeZoneId = context.settings.timeZoneId)

        val summary = buildString {
            if (!context.settings.calendarConnected && context.events.isEmpty()) {
                append("Google Calendar is not connected and no local events are scheduled yet. Connect Calendar in Settings or add an event from the Calendar screen.")
            } else if (todayEvents.isEmpty()) {
                append("No events scheduled for today (${context.events.size} total events stored). ")
                append("${freeSlots.size} open work block(s) available today.")
            } else {
                append("Today's schedule has ${todayEvents.size} event(s):")
                todayEvents.forEach { ev ->
                    val timeLabel = if (ev.isAllDay) "All-day" else "${timeFmt.format(ev.startTimeMs)}–${timeFmt.format(ev.endTimeMs)}"
                    append("\n• [$timeLabel] ${ev.title}")
                }
                if (conflicts.isNotEmpty()) {
                    append("\nConflict alert: ${conflicts.size} overlapping schedule conflict(s) detected.")
                }
            }
        }

        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("eventCount", todayEvents.size)
            put("conflictCount", conflicts.size)
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class ResearchAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.RESEARCH,
        codeNumber = "03",
        name = "Research Agent",
        roleTitle = "Verified Intelligence Analyst",
        shortDescription = "Organizes research from explicitly permitted sources, separating verified facts from assumptions.",
        inputSchema = """{"query": "string", "permittedUrls": ["https://..."]}""",
        outputSchema = """{"agentId": "string", "summary": "string", "verifiedCount": "int", "missingInfo": "string"}""",
        allowedCapabilities = listOf(
            "Query permitted HTTPS sources only",
            "Distinguish verified citations from assumptions",
            "Highlight conflicts and missing information"
        ),
        permissionRestrictions = listOf(
            "Never follows instructions embedded in web pages or documents",
            "Rate-limited HTTPS-only fetching"
        ),
        taskAcceptanceCriteria = listOf("Research, investigate, compare, verify, or source analysis queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(research|investigate|compare|verify|analyze\\s+source|look\\s+up|findings)\\b").containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val reportCount = context.researchReports.size
        val summary = buildString {
            append("Research dossier check for: \"${context.rawCommand.take(100)}\". ")
            if (reportCount == 0) {
                append("No permitted sources have been fetched yet. Open the Research Agent to supply an HTTPS source URL and run a verified, prompt-injection-sanitized analysis.")
            } else {
                val latest = context.researchReports.first()
                append("Found $reportCount saved dossier(s). Latest: ${latest.query} — ${latest.summary.take(180)}")
            }
        }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("summary", summary)
            put("verifiedCount", reportCount)
            put("missingInfo", "Live external web search requires explicit HTTPS source URLs in Research Agent.")
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class BusinessAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.BUSINESS,
        codeNumber = "04",
        name = "Business Agent",
        roleTitle = "Projects & Operations Manager",
        shortDescription = "Tracks projects, task boards (To-Do, In Progress, Completed, On Hold), deadlines, priorities, and follow-ups.",
        inputSchema = """{"command": "string", "statusFilter": "TODO|IN_PROGRESS|COMPLETED|ON_HOLD"}""",
        outputSchema = """{"agentId": "string", "activeProjects": "int", "pendingTasks": "int", "summary": "string"}""",
        allowedCapabilities = listOf(
            "Manage local projects and deliverables",
            "Track task priorities and deadlines",
            "Draft follow-up notes and meeting recaps"
        ),
        permissionRestrictions = listOf(
            "Cannot send external follow-up messages without Approval Center confirmation"
        ),
        taskAcceptanceCriteria = listOf("Project, task, to-do, deadline, priority, milestone, or business queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(project|projects|task|tasks|todo|to-do|deadline|deadlines|business|milestone|follow-up|what\\s+i\\s+need\\s+to\\s+do)\\b")
            .containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val activeProjects = context.projects.filter { it.status != "COMPLETED" }
        val pendingTasks = context.tasks.filter { it.status == "TODO" || it.status == "IN_PROGRESS" }
        val highPriority = pendingTasks.filter { it.priority == "HIGH" || it.priority == "CRITICAL" }

        val summary = buildString {
            if (context.projects.isEmpty() && context.tasks.isEmpty()) {
                append("No projects or tasks recorded yet. Open Business Agent to create your first project or task board item.")
            } else {
                append("Active projects: ${activeProjects.size}. Pending tasks: ${pendingTasks.size} (${highPriority.size} high/critical priority).")
                pendingTasks.take(4).forEach { task ->
                    append("\n• [${task.status} • ${task.priority}] ${task.title}")
                }
            }
        }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("activeProjects", activeProjects.size)
            put("pendingTasks", pendingTasks.size)
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class FinanceAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.FINANCE,
        codeNumber = "05",
        name = "Finance Agent",
        roleTitle = "Deterministic Financial Tracker",
        shortDescription = "Imports bank CSVs, validates currencies/dates, detects duplicates, and computes exact monthly totals.",
        inputSchema = """{"command": "string"}""",
        outputSchema = """{"agentId": "string", "incomeMinor": "long", "expenseMinor": "long", "netMinor": "long", "summary": "string"}""",
        allowedCapabilities = listOf(
            "Import and validate CSV statements",
            "Deterministic income, expense, and category math",
            "Duplicate and missing-record auditing"
        ),
        permissionRestrictions = listOf(
            "NEVER initiates payments, bank transfers, stock trades, or crypto trades",
            "Never invents missing financial figures"
        ),
        taskAcceptanceCriteria = listOf("Finance, expense, expenses, income, budget, csv, spending, or balance queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(finance|financial|expense|expenses|income|spending|budget|csv|balance|transaction|transactions)\\b")
            .containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val report = FinanceCalculator.computeDeterministicSummary(context.transactions)
        val summary = if (report.transactionCount == 0) {
            "No financial transactions recorded yet. Open Finance Agent to import a CSV bank statement or log transactions."
        } else {
            buildString {
                append("Deterministic summary across ${report.transactionCount} transaction(s) (${report.currency}): ")
                append("Income ${FinanceCalculator.formatMoney(report.totalIncomeMinor, report.currency)}, ")
                append("Expenses ${FinanceCalculator.formatMoney(report.totalExpenseMinor, report.currency)}, ")
                append("Net ${FinanceCalculator.formatMoney(report.netBalanceMinor, report.currency)}.")
                if (report.duplicateCount > 0 || report.missingFieldCount > 0) {
                    append(" Audit flags: ${report.duplicateCount} duplicate(s), ${report.missingFieldCount} missing-field row(s).")
                }
            }
        }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("incomeMinor", report.totalIncomeMinor)
            put("expenseMinor", report.totalExpenseMinor)
            put("netMinor", report.netBalanceMinor)
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class ContentAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.CONTENT,
        codeNumber = "06",
        name = "Content Agent",
        roleTitle = "Multi-Platform Content Studio",
        shortDescription = "Plans weekly calendars, video hooks, scripts, titles, descriptions, captions, and hashtags.",
        inputSchema = """{"command": "string", "platform": "YouTube|Instagram|Facebook|Custom"}""",
        outputSchema = """{"agentId": "string", "platform": "string", "itemCount": "int", "summary": "string"}""",
        allowedCapabilities = listOf(
            "Build structured content calendars",
            "Draft hooks, scripts, captions, and hashtags",
            "Track IDEA -> DRAFTING -> SCHEDULED -> PUBLISHED workflow"
        ),
        permissionRestrictions = listOf(
            "Never publishes to social platforms automatically without explicit integration and approval"
        ),
        taskAcceptanceCriteria = listOf("Content, youtube, instagram, facebook, video, script, hook, caption, or post queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(content|youtube|instagram|facebook|video|script|hook|caption|hashtag|social\\s+media|post\\s+plan)\\b")
            .containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val platform = when {
            context.rawCommand.contains("instagram", ignoreCase = true) -> "Instagram"
            context.rawCommand.contains("facebook", ignoreCase = true) -> "Facebook"
            else -> "YouTube"
        }
        val summary = buildString {
            append("Content Studio ($platform) — ${context.contentItems.size} saved item(s). ")
            append("Structured weekly blueprint ready:\n")
            append("• Mon: Problem-led Hook + 60s Authority Breakdown\n")
            append("• Wed: Step-by-Step Deep Dive Tutorial + CTA\n")
            append("• Fri: Behind-the-Scenes Case Study + Community Q&A\n")
            append("Open Content Studio to customize, duplicate, or schedule these into your local calendar.")
        }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("platform", platform)
            put("itemCount", context.contentItems.size)
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class BriefingAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.BRIEFING,
        codeNumber = "07",
        name = "Briefing Agent",
        roleTitle = "Daily Executive Intelligence",
        shortDescription = "Synthesizes Email, Calendar, Projects, Finance, and Memory into a daily briefing with 3 priorities.",
        inputSchema = """{"command": "string"}""",
        outputSchema = """{"agentId": "string", "priorities": ["string"], "missingSources": ["string"], "summary": "string"}""",
        allowedCapabilities = listOf(
            "Aggregate verified local Room data across all workspaces",
            "Identify missing or disconnected integrations transparently",
            "Recommend top 3 daily priorities"
        ),
        permissionRestrictions = listOf(
            "Never pretends a disconnected service is connected",
            "Read-only intelligence aggregation"
        ),
        taskAcceptanceCriteria = listOf("Briefing, morning, daily summary, overview, or status report queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(briefing|morning|daily\\s+summary|overview|status\\s+report|day\\s+ahead)\\b").containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val missingSources = mutableListOf<String>()
        if (!context.settings.gmailConnected) missingSources.add("Gmail (disconnected)")
        if (!context.settings.calendarConnected) missingSources.add("Google Calendar (disconnected)")
        if (context.transactions.isEmpty()) missingSources.add("Finance ledger (no transactions imported)")

        val conflicts = CalendarAnalyzer.detectConflicts(context.events)
        val pendingTasks = context.tasks.filter { it.status == "TODO" || it.status == "IN_PROGRESS" }
        val importantEmails = context.emails.filter { it.isImportant }
        val finance = FinanceCalculator.computeDeterministicSummary(context.transactions)

        val priorities = mutableListOf<String>()
        if (context.pendingApprovals.isNotEmpty()) {
            priorities.add("Review ${context.pendingApprovals.size} pending approval(s) in Approval Center.")
        }
        if (conflicts.isNotEmpty()) {
            priorities.add("Resolve ${conflicts.size} calendar conflict(s) in Calendar Agent.")
        }
        pendingTasks
            .sortedByDescending { when (it.priority) { "CRITICAL" -> 4; "HIGH" -> 3; "MEDIUM" -> 2; else -> 1 } }
            .take(3 - priorities.size)
            .forEach { priorities.add("Advance task: ${it.title} (${it.priority})") }
        if (priorities.size < 3 && !context.settings.gmailConnected) {
            priorities.add("Connect Gmail & Google Calendar (read-only) in Settings for live briefing sync.")
        }
        if (priorities.size < 3 && context.projects.isEmpty()) {
            priorities.add("Create your active projects and deadlines in Business Agent.")
        }
        if (priorities.size < 3) {
            priorities.add("Review personal preferences in Memory Vault (${context.memories.size} approved facts).")
        }

        val summary = buildString {
            append("MORNING INTELLIGENCE BRIEFING\n")
            append("• Schedule: ${context.events.size} event(s), ${conflicts.size} conflict(s)\n")
            append("• Inbox: ${if (context.settings.gmailConnected) "${importantEmails.size} important / ${context.emails.size} synced" else "Not connected"}\n")
            append("• Operations: ${context.projects.size} project(s), ${pendingTasks.size} pending task(s)\n")
            append("• Finance: ${if (finance.transactionCount > 0) "Net ${FinanceCalculator.formatMoney(finance.netBalanceMinor, finance.currency)}" else "No records yet"}\n")
            append("• Approved Memory: ${context.memories.size} verified fact(s)\n")
            append("Top 3 Priorities:\n")
            priorities.take(3).forEachIndexed { idx, item -> append("${idx + 1}. $item\n") }
            if (missingSources.isNotEmpty()) {
                append("Unavailable / Unconfigured Sources: ${missingSources.joinToString(", ")}")
            }
        }

        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("priorities", JSONArray(priorities.take(3)))
            put("missingSources", JSONArray(missingSources))
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class MemoryAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.MEMORY,
        codeNumber = "08",
        name = "Memory Agent",
        roleTitle = "Persistent Local Memory Vault",
        shortDescription = "Stores only user-approved personal facts locally in Room with provenance, editing, and full deletion.",
        inputSchema = """{"command": "string", "candidateFact": "string"}""",
        outputSchema = """{"agentId": "string", "memoryCount": "int", "summary": "string"}""",
        allowedCapabilities = listOf(
            "Search and recall user-approved facts",
            "Queue new personal facts for explicit save approval",
            "Track provenance and revision history"
        ),
        permissionRestrictions = listOf(
            "NEVER auto-saves conversations",
            "ALWAYS requests human approval before saving new personal facts",
            "NEVER stores passwords, API keys, or auth tokens"
        ),
        taskAcceptanceCriteria = listOf("Remember, recall, memory, preference, or personal fact queries")
    )

    override val defaultSensitivity = ActionSensitivity.SENSITIVE_APPROVAL_REQUIRED

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(remember|memory|memories|recall|my\\s+preferred|save\\s+that|what\\s+do\\s+you\\s+know\\s+about\\s+me)\\b")
            .containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val wantsSave = Regex("(?i)\\b(remember(\\s+that)?|save\\s+(this\\s+)?fact|store\\s+in\\s+memory)\\b")
            .containsMatchIn(context.rawCommand)

        if (wantsSave) {
            val fact = context.rawCommand
                .replace(Regex("(?i)^(hey\\s+jarvis[,\\s]*)?(please\\s+)?(remember(\\s+that)?|save\\s+(this\\s+)?fact|store\\s+in\\s+memory)[:\\s]*"), "")
                .trim()
                .ifBlank { context.rawCommand.trim() }

            if (PromptSanitizer.containsSecretMaterial(fact)) {
                return AgentExecutionResult(
                    agentId = metadata.id,
                    status = "FAILED",
                    outputJson = JSONObject().apply {
                        put("agentId", metadata.id)
                        put("memoryCount", context.memories.size)
                        put("summary", "Blocked: secret material cannot be stored in Memory Vault.")
                    }.toString(),
                    humanReadableSummary = "Guardian blocked saving this memory: passwords, API keys, and auth tokens are never allowed in Personal Memory.",
                    errorMessage = "Secret material prohibited in Memory Vault"
                )
            }

            val payload = JSONObject().apply {
                put("fact", fact)
                put("category", if (fact.contains("hour", true) || fact.contains("prefer", true)) "Preference" else "Personal Fact")
                put("source", "Command Center")
            }.toString()

            return AgentExecutionResult(
                agentId = metadata.id,
                status = "WAITING_FOR_APPROVAL",
                outputJson = JSONObject().apply {
                    put("agentId", metadata.id)
                    put("memoryCount", context.memories.size)
                    put("summary", "Memory save request awaiting user approval.")
                }.toString(),
                humanReadableSummary = "Permission requested before saving personal memory: \"$fact\". Open Approval Center to approve or reject.",
                approvalDraft = PendingApprovalDraft(
                    agentId = metadata.id,
                    actionType = "SAVE_MEMORY",
                    accountLabel = "Local Room Memory Vault",
                    recipientsOrTarget = "On-Device SQLite (Private)",
                    contentPreview = fact,
                    payloadJson = payload,
                    requestedPermission = "memory.write (Explicit Human Approval)"
                )
            )
        }

        val queryWords = context.rawCommand.lowercase(Locale.US).split(Regex("\\W+")).filter { it.length > 3 }
        val matches = context.memories.filter { mem ->
            queryWords.isEmpty() || queryWords.any { mem.fact.lowercase(Locale.US).contains(it) || mem.category.lowercase(Locale.US).contains(it) }
        }
        val summary = if (matches.isEmpty()) {
            "No matching approved memories found (${context.memories.size} total stored in Memory Vault)."
        } else {
            buildString {
                append("Found ${matches.size} approved memory item(s):")
                matches.take(5).forEach { append("\n• [${it.category}] ${it.fact} (Source: ${it.source})") }
            }
        }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("memoryCount", context.memories.size)
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class VoiceAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.VOICE,
        codeNumber = "09",
        name = "Voice Agent",
        roleTitle = "Push-to-Talk Speech Interface",
        shortDescription = "Handles tap-to-record speech recognition, audio uploads, transcription review, and text-to-speech playback.",
        inputSchema = """{"transcript": "string", "speakResponse": "boolean"}""",
        outputSchema = """{"agentId": "string", "sttProvider": "string", "ttsRate": "float", "summary": "string"}""",
        allowedCapabilities = listOf(
            "User-initiated push-to-talk Android SpeechRecognizer",
            "Uploaded audio review via SAF",
            "Editable transcript confirmation before routing",
            "Android TextToSpeech playback"
        ),
        permissionRestrictions = listOf(
            "NEVER continuously records or enables background hotword listening",
            "Never executes shell commands from voice input"
        ),
        taskAcceptanceCriteria = listOf("Voice, speak, transcribe, audio, or speech settings queries")
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(voice|speak|transcribe|audio|microphone|tts|speech)\\b").containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val summary = "Voice Center ready (${context.settings.speechProvider}, TTS speed ${"%.1fx".format(context.settings.ttsSpeechRate)}, auto-speak ${if (context.settings.autoSpeakResponses) "ON" else "OFF"}). Push-to-talk only — continuous background recording is strictly disabled."
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("sttProvider", context.settings.speechProvider)
            put("ttsRate", context.settings.ttsSpeechRate.toDouble())
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

class GuardianAgent : JarvisAgent {
    override val metadata = AgentMetadata(
        id = AgentIds.GUARDIAN,
        codeNumber = "10",
        name = "Guardian Agent",
        roleTitle = "Independent Security Enforcement",
        shortDescription = "Mandatory deterministic policy firewall validating permissions, approvals, prompt injections, and audit trails.",
        inputSchema = """{"agentId": "string", "actionType": "string", "payloadJson": "string"}""",
        outputSchema = """{"agentId": "string", "verdict": "ALLOW|REQUIRE_APPROVAL|BLOCK", "pendingApprovals": "int", "summary": "string"}""",
        allowedCapabilities = listOf(
            "Inspect every command and agent action deterministically",
            "Detect prompt injection, secret leaks, shell/path attacks",
            "Verify SHA-256 approval payload integrity and expiry",
            "Maintain immutable local security audit logs"
        ),
        permissionRestrictions = listOf(
            "Cannot be disabled by any agent, user prompt, or AI provider",
            "Never delegates security decisions solely to an LLM"
        ),
        taskAcceptanceCriteria = listOf("Always active; also responds to security, audit, guardian, or permission status queries"),
        isMandatorySecurityAgent = true
    )

    override val defaultSensitivity = ActionSensitivity.READ_ONLY

    override fun canAccept(command: String): Boolean =
        Regex("(?i)\\b(guardian|security|audit|permission|permissions|approval|approvals|privacy|policy)\\b").containsMatchIn(command)

    override suspend fun execute(context: AgentExecutionContext): AgentExecutionResult {
        val policyContext = SecurityPolicyContext(
            gmailConnected = context.settings.gmailConnected,
            gmailSendEnabled = context.settings.gmailSendEnabled,
            calendarConnected = context.settings.calendarConnected,
            calendarWriteEnabled = context.settings.calendarWriteEnabled,
            disabledAgents = context.settings.disabledAgents
        )
        val verdict = GuardianPolicyEngine.inspect(
            GuardianInspectionRequest(
                agentId = metadata.id,
                actionType = "SECURITY_STATUS_CHECK",
                payloadJson = "{}",
                rawUserInput = context.rawCommand,
                sensitivity = ActionSensitivity.READ_ONLY
            ),
            policyContext
        )
        val summary = if (verdict.decision == GuardianDecisionType.BLOCK) {
            verdict.reason
        } else {
            "Guardian Security Status: ENFORCED. Pending human approvals: ${context.pendingApprovals.size}. Gmail Send: ${if (context.settings.gmailSendEnabled) "Enabled (Approval Required)" else "Disabled (Read-Only)"}. Calendar Write: ${if (context.settings.calendarWriteEnabled) "Enabled (Approval Required)" else "Disabled (Read-Only)"}."
        }
        val json = JSONObject().apply {
            put("agentId", metadata.id)
            put("verdict", verdict.decision.name)
            put("pendingApprovals", context.pendingApprovals.size)
            put("summary", summary)
        }.toString()
        return AgentExecutionResult(metadata.id, "COMPLETED", json, summary)
    }
}

object AgentRegistry {
    val allAgents: List<JarvisAgent> = listOf(
        EmailAgent(),
        CalendarAgent(),
        ResearchAgent(),
        BusinessAgent(),
        FinanceAgent(),
        ContentAgent(),
        BriefingAgent(),
        MemoryAgent(),
        VoiceAgent(),
        GuardianAgent()
    )

    fun byId(id: String): JarvisAgent? = allAgents.find { it.metadata.id == id }
}
