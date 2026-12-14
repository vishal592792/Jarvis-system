package com.example.jarvis.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.jarvis.agents.AgentIds
import com.example.jarvis.agents.AgentRegistry
import com.example.jarvis.agents.FinanceCalculator
import com.example.jarvis.agents.FinanceSummaryReport
import com.example.jarvis.core.database.AgentTaskEntity
import com.example.jarvis.core.database.ApprovalRequestEntity
import com.example.jarvis.core.database.AuditLogEntity
import com.example.jarvis.core.database.CalendarEventEntity
import com.example.jarvis.core.database.CommandRunEntity
import com.example.jarvis.core.database.ContentItemEntity
import com.example.jarvis.core.database.EmailEntity
import com.example.jarvis.core.database.MemoryEntity
import com.example.jarvis.core.database.ProjectEntity
import com.example.jarvis.core.database.ResearchReportEntity
import com.example.jarvis.core.database.TaskEntity
import com.example.jarvis.core.database.TransactionEntity
import com.example.jarvis.core.preferences.AiProviderMode
import com.example.jarvis.core.preferences.JarvisSettings
import com.example.jarvis.data.JarvisContainer
import com.example.jarvis.orchestrator.OrchestrationLiveState
import com.example.jarvis.voice.VoiceUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class JarvisViewModel(private val container: JarvisContainer) : ViewModel() {
    private val repo = container.repository
    private val orchestrator = container.orchestrator
    private val voice = container.voiceEngine

    val settings: StateFlow<JarvisSettings> = repo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JarvisSettings())

    val emails: StateFlow<List<EmailEntity>> = repo.emails
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<CalendarEventEntity>> = repo.events
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val researchReports: StateFlow<List<ResearchReportEntity>> = repo.researchReports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<ProjectEntity>> = repo.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasks: StateFlow<List<TaskEntity>> = repo.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<TransactionEntity>> = repo.transactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val financeSummary: StateFlow<FinanceSummaryReport> = repo.transactions
        .map { FinanceCalculator.computeDeterministicSummary(it) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            FinanceCalculator.computeDeterministicSummary(emptyList())
        )

    val contentItems: StateFlow<List<ContentItemEntity>> = repo.contentItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repo.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val commandRuns: StateFlow<List<CommandRunEntity>> = repo.commandRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agentTasks: StateFlow<List<AgentTaskEntity>> = repo.agentTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val approvals: StateFlow<List<ApprovalRequestEntity>> = repo.approvals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val orchestrationState: StateFlow<OrchestrationLiveState> = orchestrator.liveState
    val voiceState: StateFlow<VoiceUiState> = voice.state

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _exportedJson = MutableStateFlow<String?>(null)
    val exportedJson: StateFlow<String?> = _exportedJson.asStateFlow()

    private val _customApiTestStatus = MutableStateFlow<String?>(null)
    val customApiTestStatus: StateFlow<String?> = _customApiTestStatus.asStateFlow()

    private var activeCommandJob: Job? = null

    val isOnline: Boolean
        get() = container.networkMonitor.isOnline()

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearExportedJson() {
        _exportedJson.value = null
    }

    private fun postNotice(message: String) {
        _statusBanner.value = message
    }

    // ---- ORCHESTRATOR COMMANDS ----
    fun submitCommand(raw: String, source: String = "TEXT") {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        activeCommandJob?.cancel()
        activeCommandJob = viewModelScope.launch {
            try {
                val run = orchestrator.executeCommand(trimmed, source)
                if (settings.value.autoSpeakResponses && run.combinedResponse.isNotBlank()) {
                    voice.speak(run.combinedResponse, settings.value.ttsSpeechRate)
                }
                if (run.status == "WAITING_APPROVAL") {
                    postNotice("Sensitive action queued in Approval Center for your review.")
                }
            } catch (ce: CancellationException) {
                postNotice("Command cancelled.")
            } catch (e: Exception) {
                postNotice(e.localizedMessage ?: "Command failed.")
            }
        }
    }

    fun cancelActiveCommand() {
        activeCommandJob?.cancel()
        activeCommandJob = null
    }

    // ---- VOICE ----
    fun startPushToTalk() = voice.startPushToTalk()
    fun stopPushToTalk() = voice.stopListening()
    fun updateVoiceTranscript(text: String) = voice.updateTranscript(text)
    fun setUploadedAudio(name: String) = voice.setUploadedAudioInfo(name)
    fun speakText(text: String) = voice.speak(text, settings.value.ttsSpeechRate)
    fun stopSpeaking() = voice.stopSpeaking()

    // ---- EMAIL ----
    fun connectGmail(email: String, oauthToken: String) = viewModelScope.launch {
        repo.connectGmailOAuth(email, oauthToken)
            .onSuccess {
                postNotice("Gmail connected (read-only OAuth). Syncing inbox…")
                syncGmail()
            }
            .onFailure { postNotice(it.message ?: "Failed to connect Gmail.") }
    }

    fun disconnectGmail() = viewModelScope.launch {
        repo.disconnectGmail()
        postNotice("Gmail disconnected and credentials revoked.")
    }

    fun syncGmail() = viewModelScope.launch {
        _isBusy.value = true
        repo.syncGmailInbox()
            .onSuccess { count -> postNotice("Synced $count Gmail message(s).") }
            .onFailure { postNotice(it.message ?: "Gmail sync failed.") }
        _isBusy.value = false
    }

    fun saveReplyDraft(email: EmailEntity, draft: String) = viewModelScope.launch {
        repo.saveEmailReplyDraft(email, draft)
        postNotice("Reply draft saved locally.")
    }

    fun requestSendEmail(email: EmailEntity, draft: String) = viewModelScope.launch {
        repo.queueEmailSendApproval(email, draft)
            .onSuccess { postNotice(it) }
            .onFailure { postNotice(it.message ?: "Send blocked by Guardian.") }
    }

    // ---- CALENDAR ----
    fun connectCalendar(email: String, oauthToken: String) = viewModelScope.launch {
        repo.connectCalendarOAuth(email, oauthToken)
            .onSuccess {
                postNotice("Google Calendar connected (read-only OAuth). Syncing events…")
                syncCalendar()
            }
            .onFailure { postNotice(it.message ?: "Failed to connect Calendar.") }
    }

    fun disconnectCalendar() = viewModelScope.launch {
        repo.disconnectCalendar()
        postNotice("Google Calendar disconnected.")
    }

    fun syncCalendar() = viewModelScope.launch {
        _isBusy.value = true
        repo.syncGoogleCalendar()
            .onSuccess { count -> postNotice("Synced $count calendar event(s).") }
            .onFailure { postNotice(it.message ?: "Calendar sync failed.") }
        _isBusy.value = false
    }

    fun requestCreateCalendarEvent(
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        isAllDay: Boolean,
        location: String
    ) = viewModelScope.launch {
        repo.queueCalendarEventApproval(title, description, startMs, endMs, isAllDay, location)
            .onSuccess { postNotice(it) }
            .onFailure { postNotice(it.message ?: "Calendar creation blocked by Guardian.") }
    }

    fun deleteCalendarEvent(id: String) = viewModelScope.launch {
        repo.deleteCalendarEvent(id)
        postNotice("Calendar event deleted.")
    }

    // ---- RESEARCH ----
    fun runResearch(query: String, permittedUrl: String) = viewModelScope.launch {
        if (query.isBlank()) {
            postNotice("Enter a research question first.")
            return@launch
        }
        _isBusy.value = true
        repo.runPermittedResearch(query, permittedUrl)
            .onSuccess { postNotice("Research dossier saved.") }
            .onFailure { postNotice(it.message ?: "Research failed.") }
        _isBusy.value = false
    }

    fun deleteResearchReport(id: String) = viewModelScope.launch {
        repo.deleteResearchReport(id)
    }

    // ---- PROJECTS & TASKS ----
    fun saveProject(
        id: String? = null,
        name: String,
        description: String,
        deadlineMs: Long?,
        status: String,
        meetingNotes: String,
        followUpDraft: String
    ) = viewModelScope.launch {
        if (name.isBlank()) {
            postNotice("Project name is required.")
            return@launch
        }
        repo.upsertProject(
            ProjectEntity(
                id = id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                description = description.trim(),
                deadlineMs = deadlineMs,
                status = status,
                meetingNotes = meetingNotes.trim(),
                followUpDraft = followUpDraft.trim(),
                createdAtMs = System.currentTimeMillis()
            )
        )
        postNotice("Project saved.")
    }

    fun deleteProject(id: String) = viewModelScope.launch {
        repo.deleteProject(id)
        postNotice("Project deleted.")
    }

    fun saveTask(
        id: String? = null,
        projectId: String?,
        title: String,
        notes: String,
        status: String,
        priority: String,
        deadlineMs: Long?
    ) = viewModelScope.launch {
        if (title.isBlank()) {
            postNotice("Task title is required.")
            return@launch
        }
        repo.upsertTask(
            TaskEntity(
                id = id ?: UUID.randomUUID().toString(),
                projectId = projectId,
                title = title.trim(),
                notes = notes.trim(),
                status = status,
                priority = priority,
                deadlineMs = deadlineMs,
                createdAtMs = System.currentTimeMillis()
            )
        )
        postNotice("Task saved.")
    }

    fun updateTaskStatus(task: TaskEntity, newStatus: String) = viewModelScope.launch {
        repo.upsertTask(task.copy(status = newStatus))
    }

    fun deleteTask(id: String) = viewModelScope.launch {
        repo.deleteTask(id)
        postNotice("Task deleted.")
    }

    // ---- FINANCE ----
    fun addTransaction(
        description: String,
        amountText: String,
        currency: String,
        type: String,
        category: String,
        dateMs: Long
    ) = viewModelScope.launch {
        val amount = amountText.toDoubleOrNull()
        if (amount == null || amount <= 0.0) {
            postNotice("Enter a valid positive numeric amount.")
            return@launch
        }
        repo.addManualTransaction(description, amount, currency, type, category, dateMs)
            .onSuccess { postNotice("Transaction recorded.") }
            .onFailure { postNotice(it.message ?: "Invalid transaction.") }
    }

    fun importFinanceCsv(uri: Uri) = viewModelScope.launch {
        _isBusy.value = true
        repo.importFinanceCsv(uri)
            .onSuccess { res ->
                postNotice("Imported ${res.imported.size} rows (${res.duplicateRows} duplicates, ${res.skippedRows} skipped).")
            }
            .onFailure { postNotice(it.message ?: "CSV import failed.") }
        _isBusy.value = false
    }

    fun deleteTransaction(id: String) = viewModelScope.launch {
        repo.deleteTransaction(id)
    }

    // ---- CONTENT STUDIO ----
    fun saveContentItem(item: ContentItemEntity) = viewModelScope.launch {
        if (item.title.isBlank()) {
            postNotice("Content title is required.")
            return@launch
        }
        repo.upsertContentItem(item.copy(updatedAtMs = System.currentTimeMillis()))
        postNotice("Content item saved.")
    }

    fun duplicateContentItem(item: ContentItemEntity) = viewModelScope.launch {
        repo.duplicateContentItem(item)
        postNotice("Content item duplicated.")
    }

    fun deleteContentItem(id: String) = viewModelScope.launch {
        repo.deleteContentItem(id)
        postNotice("Content item deleted.")
    }

    // ---- MEMORY VAULT ----
    fun requestMemorySave(fact: String, category: String, source: String) = viewModelScope.launch {
        repo.requestMemorySaveApproval(fact, category, source)
            .onSuccess { postNotice(it) }
            .onFailure { postNotice(it.message ?: "Memory blocked by Guardian.") }
    }

    fun editMemory(memory: MemoryEntity, newFact: String, newCategory: String) = viewModelScope.launch {
        repo.updateMemory(memory, newFact, newCategory)
            .onSuccess { postNotice("Memory updated.") }
            .onFailure { postNotice(it.message ?: "Update blocked.") }
    }

    fun deleteMemory(id: String) = viewModelScope.launch {
        repo.deleteMemory(id)
        postNotice("Memory permanently deleted.")
    }

    // ---- APPROVALS ----
    fun resolveApproval(id: String, decision: String) = viewModelScope.launch {
        repo.resolveApproval(id, decision)
            .onSuccess { postNotice(it) }
            .onFailure { postNotice(it.message ?: "Approval could not be completed.") }
    }

    // ---- SETTINGS & PRIVACY ----
    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { repo.preferences.setDarkTheme(enabled) }
    fun setUse24HourClock(enabled: Boolean) = viewModelScope.launch { repo.preferences.setUse24HourClock(enabled) }
    fun setTimeZone(tz: String) = viewModelScope.launch { repo.preferences.setTimeZone(tz) }
    fun setDateFormat(fmt: String) = viewModelScope.launch { repo.preferences.setDateFormat(fmt) }
    fun setLanguage(lang: String) = viewModelScope.launch { repo.preferences.setLanguage(lang) }
    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { repo.preferences.setNotificationsEnabled(enabled) }
    fun setAiProvider(mode: AiProviderMode) = viewModelScope.launch { repo.preferences.setAiProvider(mode) }
    fun setForceOffline(enabled: Boolean) = viewModelScope.launch { repo.preferences.setForceOffline(enabled) }
    fun updateAiBudgets(maxTokens: Int, dailyRequests: Int, spendLimit: Double, timeoutSec: Int) = viewModelScope.launch {
        repo.preferences.setAiBudgets(maxTokens, dailyRequests, spendLimit, timeoutSec)
        postNotice("AI limits saved.")
    }
    fun toggleAgent(agentId: String, enabled: Boolean) = viewModelScope.launch {
        if (agentId == AgentIds.GUARDIAN) {
            postNotice("Guardian security enforcement cannot be disabled.")
            return@launch
        }
        repo.preferences.toggleAgentEnabled(agentId, enabled)
    }
    fun updateVoiceSettings(rate: Float, autoSpeak: Boolean, voiceName: String) = viewModelScope.launch {
        repo.preferences.setVoiceSettings(rate, autoSpeak, voiceName)
    }
    fun setGmailSendEnabled(enabled: Boolean) = viewModelScope.launch {
        repo.preferences.setGmailSendEnabled(enabled)
        repo.recordAudit(AgentIds.GUARDIAN, "PERMISSION_CHANGE", "WARN", "Gmail Send permission set to $enabled")
    }
    fun setCalendarWriteEnabled(enabled: Boolean) = viewModelScope.launch {
        repo.preferences.setCalendarWriteEnabled(enabled)
        repo.recordAudit(AgentIds.GUARDIAN, "PERMISSION_CHANGE", "WARN", "Calendar Write permission set to $enabled")
    }
    fun setRetentionDays(days: Int) = viewModelScope.launch { repo.preferences.setRetentionDays(days) }
    fun saveCustomCredential(value: String) = viewModelScope.launch {
        container.vault.putSecret(com.example.jarvis.core.security.SecureVault.KEY_CUSTOM_API_CREDENTIAL, value.trim())
        repo.recordAudit(AgentIds.GUARDIAN, "VAULT_UPDATED", "INFO", "Encrypted custom credential saved in Android Keystore.")
        postNotice("Credential encrypted in Android Keystore.")
    }

    fun saveCustomApiProvider(
        providerLabel: String,
        baseUrl: String,
        model: String,
        apiKey: String
    ) = viewModelScope.launch {
        val trimmedUrl = baseUrl.trim()
        if (!com.example.jarvis.core.ai.CustomEndpointValidator.isAllowedEndpoint(trimmedUrl)) {
            postNotice("Endpoint must use HTTPS (or localhost/LAN HTTP for Ollama/LM Studio).")
            return@launch
        }
        repo.preferences.setCustomApiConfig(providerLabel, trimmedUrl, model)
        if (apiKey.isNotBlank()) {
            container.vault.putSecret(com.example.jarvis.core.security.SecureVault.KEY_CUSTOM_API_CREDENTIAL, apiKey.trim())
        }
        repo.preferences.setAiProvider(AiProviderMode.CUSTOM_API_PROVIDER)
        repo.recordAudit(
            AgentIds.GUARDIAN,
            "CUSTOM_AI_CONFIGURED",
            "INFO",
            "Configured Custom AI Provider ($providerLabel • $model)",
            "Endpoint: $trimmedUrl (API key stored in Android Keystore)"
        )
        _customApiTestStatus.value = null
        postNotice("Custom AI API Provider saved and activated.")
    }

    fun revokeCustomApiKey() = viewModelScope.launch {
        container.vault.removeSecret(com.example.jarvis.core.security.SecureVault.KEY_CUSTOM_API_CREDENTIAL)
        _customApiTestStatus.value = "API key revoked from Android Keystore."
        repo.recordAudit(AgentIds.GUARDIAN, "CUSTOM_AI_KEY_REVOKED", "WARN", "Revoked custom AI API key from Keystore.")
        postNotice("Custom AI API key removed from Android Keystore.")
    }

    fun testCustomApiConnection() = viewModelScope.launch {
        _isBusy.value = true
        _customApiTestStatus.value = "Testing custom API endpoint…"
        val current = repo.preferences.current()
        container.aiRouter.testCustomProvider(current)
            .onSuccess { msg ->
                _customApiTestStatus.value = msg
                postNotice("Custom AI Provider connected!")
            }
            .onFailure { err ->
                val detail = "Connection failed: ${err.message ?: "Unknown error"}"
                _customApiTestStatus.value = detail
                postNotice(detail)
            }
        _isBusy.value = false
    }

    fun getMaskedCustomCredential(): String? =
        container.vault.getMaskedPreview(com.example.jarvis.core.security.SecureVault.KEY_CUSTOM_API_CREDENTIAL)
    fun clearCommandHistory() = viewModelScope.launch {
        repo.clearCommandHistory()
        postNotice("Command history cleared.")
    }
    fun deleteAllMemories() = viewModelScope.launch {
        repo.deleteAllMemories()
        postNotice("All local memories deleted.")
    }
    fun deleteImportedCsv() = viewModelScope.launch {
        repo.deleteImportedCsvFiles()
        postNotice("Imported CSV finance records removed.")
    }
    fun revokeConnectedServices() = viewModelScope.launch {
        repo.revokeAllConnectedServices()
        postNotice("All integrations disconnected and credentials revoked.")
    }
    fun exportData() = viewModelScope.launch {
        _exportedJson.value = repo.exportLocalDataJson()
    }
    fun wipeAllData() = viewModelScope.launch {
        repo.wipeAllApplicationData()
        postNotice("All local Project Jarvis data wiped.")
    }

    fun allAgentDefinitions() = AgentRegistry.allAgents

    override fun onCleared() {
        super.onCleared()
        voice.release()
    }

    class Factory(private val container: JarvisContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return JarvisViewModel(container) as T
        }
    }
}
