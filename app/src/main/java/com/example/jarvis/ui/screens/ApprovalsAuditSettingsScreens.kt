package com.example.jarvis.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.jarvis.core.network.WorkspaceService
import com.example.jarvis.core.preferences.AiProviderMode
import com.example.jarvis.ui.components.BentoCard
import com.example.jarvis.ui.components.EmptyWorkspaceCard
import com.example.jarvis.ui.components.JarvisScreenTopBar
import com.example.jarvis.ui.components.SectionHeader
import com.example.jarvis.ui.components.StatusPill
import com.example.jarvis.ui.components.formatTimestamp
import com.example.jarvis.ui.components.statusColorFor
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.delay

@Composable
fun ActivityAndGuardianScreen(
    viewModel: JarvisViewModel,
    initialTab: String = "Approvals",
    onBack: (() -> Unit)? = null
) {
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var severityFilter by rememberSaveable { mutableStateOf("ALL") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(activeTab) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val filteredLogs = if (severityFilter == "ALL") auditLogs else auditLogs.filter { it.severity == severityFilter }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "10 • Guardian & Activity",
            subtitle = "Cryptographically bound approvals & immutable audit log",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Approvals", "Audit Log").forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = {
                                val badge = if (tab == "Approvals") " (${approvals.count { it.status == "PENDING" }})" else " (${auditLogs.size})"
                                Text("$tab$badge")
                            }
                        )
                    }
                }
            }

            if (activeTab == "Approvals") {
                if (approvals.isEmpty()) {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Filled.GppGood,
                            title = "No Approval Requests",
                            description = "Sensitive operations (saving personal memory, creating/modifying calendar events, sending emails) appear here with SHA-256 payload locks and automatic expiration."
                        )
                    }
                } else {
                    items(approvals, key = { it.id }) { req ->
                        val remainingSec = ((req.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
                        val isPending = req.status == "PENDING"
                        BentoCard(accentBorder = isPending, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(req.actionType, style = MaterialTheme.typography.titleMedium)
                                StatusPill(req.status, statusColorFor(req.status))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Agent: ${req.agentId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("Account: ${req.accountLabel}", style = MaterialTheme.typography.bodySmall)
                            Text("Target / Recipients: ${req.recipientsOrTarget}", style = MaterialTheme.typography.bodySmall)
                            Text("Permission: ${req.requestedPermission}", style = MaterialTheme.typography.bodySmall, color = WarmAmber)
                            Spacer(Modifier.height(6.dp))
                            Text("Payload Preview:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(req.contentPreview, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "SHA-256 Binding: ${req.payloadHash.take(24)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isPending) {
                                Text(
                                    text = if (remainingSec > 0) "Expires in ${remainingSec / 60}m ${remainingSec % 60}s" else "EXPIRED — re-submit required",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (remainingSec > 60) WarmAmber else CriticalRed
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.resolveApproval(req.id, "APPROVED") },
                                        enabled = remainingSec > 0,
                                        colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                                        modifier = Modifier.weight(1f).testTag("approve_btn_${req.id}")
                                    ) { Text("Approve") }
                                    OutlinedButton(
                                        onClick = { viewModel.resolveApproval(req.id, "REJECTED") },
                                        modifier = Modifier.weight(1f).testTag("reject_btn_${req.id}")
                                    ) { Text("Reject") }
                                    TextButton(
                                        onClick = { viewModel.resolveApproval(req.id, "CANCELLED") }
                                    ) { Text("Cancel") }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("ALL", "SECURITY_BLOCK", "APPROVAL", "WARN", "INFO")) { sev ->
                            FilterChip(selected = severityFilter == sev, onClick = { severityFilter = sev }, label = { Text(sev) })
                        }
                    }
                }
                if (filteredLogs.isEmpty()) {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Filled.History,
                            title = "No Audit Events Yet",
                            description = "All commands, permission changes, approval decisions, and Guardian blocks are logged chronologically."
                        )
                    }
                } else {
                    items(filteredLogs, key = { it.id }) { log ->
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(log.severity, statusColorFor(log.severity))
                                Text(
                                    formatTimestamp(log.timestampMs, settings.use24HourClock),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(log.summary, style = MaterialTheme.typography.titleSmall)
                            Text("${log.eventType} • ${log.agentId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            if (log.details.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exportedJson by viewModel.exportedJson.collectAsStateWithLifecycle()
    val customApiTestStatus by viewModel.customApiTestStatus.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var showGmailDialog by remember { mutableStateOf(false) }
    var showCalDialog by remember { mutableStateOf(false) }
    var showCustomAiDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "Settings & Privacy",
            subtitle = "Integrations, AI budgets, agents, voice & retention"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // GENERAL
            item {
                SectionHeader("General")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    SettingSwitchRow("Obsidian Dark Theme", settings.darkTheme) { viewModel.setDarkTheme(it) }
                    SettingSwitchRow("24-Hour Clock", settings.use24HourClock) { viewModel.setUse24HourClock(it) }
                    SettingSwitchRow("Upcoming Event Notifications", settings.notificationsEnabled) { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setNotificationsEnabled(enable)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Time Zone: ${settings.timeZoneId} • Format: ${settings.dateFormat} • ${settings.language}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // AI ENGINE & BUDGETS
            item {
                SectionHeader("AI Provider & Custom API")
                BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                    Text("Active AI Engine", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AiProviderMode.entries) { mode ->
                            FilterChip(
                                selected = settings.aiProviderMode == mode,
                                onClick = { viewModel.setAiProvider(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("ai_mode_chip_${mode.name}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    val maskedKey = viewModel.getMaskedCustomCredential()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Custom API: ${settings.customApiProviderLabel} (${settings.customApiModel})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = settings.customApiBaseUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = if (maskedKey != null) "Keystore Key: $maskedKey" else "API Key: Not configured (optional for local Ollama)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (maskedKey != null) VerifiedEmerald else WarmAmber
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showCustomAiDialog = true },
                            modifier = Modifier.weight(1f).testTag("configure_custom_ai_btn")
                        ) {
                            Text("Configure Custom API")
                        }
                        OutlinedButton(
                            onClick = { viewModel.testCustomApiConnection() },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("test_custom_ai_btn")
                        ) {
                            Text(if (isBusy) "Testing…" else "Test API")
                        }
                    }

                    if (!customApiTestStatus.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        val isOk = customApiTestStatus.orEmpty().startsWith("Connected")
                        StatusPill(
                            text = customApiTestStatus.orEmpty(),
                            color = if (isOk) VerifiedEmerald else CriticalRed
                        )
                    }

                    if (settings.aiProviderMode == AiProviderMode.FIREBASE_AI_LOGIC) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.firebase_ai_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmAmber
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow("Force Offline Mode", settings.forceOfflineMode) { viewModel.setForceOffline(it) }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Requests used: ${settings.requestsUsedToday}/${settings.dailyRequestBudget} • Max tokens: ${settings.maxTokensPerCommand} • Timeout: ${settings.commandTimeoutSeconds}s • Spend Cap: $${"%.2f".format(settings.monthlySpendLimitUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // INTEGRATIONS
            item {
                SectionHeader("External Integrations (Read-Only Defaults)")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Gmail API v1", style = MaterialTheme.typography.titleSmall)
                            Text(if (settings.gmailConnected) "Connected: ${settings.gmailAccountEmail}" else "Disconnected (Read-only default)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (settings.gmailConnected) {
                            OutlinedButton(onClick = { viewModel.disconnectGmail() }) { Text("Disconnect") }
                        } else {
                            Button(onClick = { showGmailDialog = true }) { Text("Connect") }
                        }
                    }
                    SettingSwitchRow("Enable Gmail Send (Approval Required)", settings.gmailSendEnabled) {
                        viewModel.setGmailSendEnabled(it)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google Calendar API v3", style = MaterialTheme.typography.titleSmall)
                            Text(if (settings.calendarConnected) "Connected: ${settings.calendarAccountEmail}" else "Disconnected (Read-only default)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (settings.calendarConnected) {
                            OutlinedButton(onClick = { viewModel.disconnectCalendar() }) { Text("Disconnect") }
                        } else {
                            Button(onClick = { showCalDialog = true }) { Text("Connect") }
                        }
                    }
                    SettingSwitchRow("Enable Calendar Write (Approval Required)", settings.calendarWriteEnabled) {
                        viewModel.setCalendarWriteEnabled(it)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Whisper Local Model: Unavailable (Download ~142MB offline pack required; Android SpeechRecognizer active).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // AGENT SETTINGS
            item {
                SectionHeader("Agent Enablement & Boundaries")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    viewModel.allAgentDefinitions().forEach { agent ->
                        val meta = agent.metadata
                        val enabled = meta.isMandatorySecurityAgent || meta.id !in settings.disabledAgents
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${meta.codeNumber} • ${meta.name}", style = MaterialTheme.typography.bodyMedium)
                                if (meta.isMandatorySecurityAgent) {
                                    Text("Mandatory security agent (locked ON)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Switch(
                                checked = enabled,
                                enabled = !meta.isMandatorySecurityAgent,
                                onCheckedChange = { viewModel.toggleAgent(meta.id, it) }
                            )
                        }
                    }
                }
            }

            // PRIVACY & DATA RETENTION
            item {
                SectionHeader("Privacy & Data Retention (${settings.retentionDays} days)")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 30, 90, 365).forEach { days ->
                            FilterChip(
                                selected = settings.retentionDays == days,
                                onClick = { viewModel.setRetentionDays(days) },
                                label = { Text("${days}d") }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.clearCommandHistory() }, modifier = Modifier.fillMaxWidth()) { Text("Clear Command History") }
                        OutlinedButton(onClick = { viewModel.deleteAllMemories() }, modifier = Modifier.fillMaxWidth()) { Text("Delete All Approved Memories") }
                        OutlinedButton(onClick = { viewModel.deleteImportedCsv() }, modifier = Modifier.fillMaxWidth()) { Text("Delete Imported Finance CSV Records") }
                        OutlinedButton(onClick = { viewModel.revokeConnectedServices() }, modifier = Modifier.fillMaxWidth()) { Text("Revoke Credentials & Disconnect Accounts") }
                        OutlinedButton(onClick = { viewModel.exportData() }, modifier = Modifier.fillMaxWidth()) { Text("Export Local Data Summary (JSON)") }
                        Button(
                            onClick = { showWipeConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = CriticalRed),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Delete All Application Data") }
                    }
                }
            }
        }
    }

    if (showGmailDialog) {
        OAuthConnectDialog(
            service = WorkspaceService.GMAIL,
            title = "Connect Gmail (Read-Only)",
            scopeNote = "Read-only OAuth scope encrypted via Android Keystore.",
            onDismiss = { showGmailDialog = false },
            onConfirm = { acc, tok ->
                viewModel.connectGmail(acc, tok)
                showGmailDialog = false
            }
        )
    }

    if (showCalDialog) {
        OAuthConnectDialog(
            service = WorkspaceService.CALENDAR,
            title = "Connect Google Calendar (Read-Only)",
            scopeNote = "Read-only OAuth scope encrypted via Android Keystore.",
            onDismiss = { showCalDialog = false },
            onConfirm = { acc, tok ->
                viewModel.connectCalendar(acc, tok)
                showCalDialog = false
            }
        )
    }

    if (showCustomAiDialog) {
        CustomAiProviderDialog(
            initialLabel = settings.customApiProviderLabel,
            initialUrl = settings.customApiBaseUrl,
            initialModel = settings.customApiModel,
            maskedExistingKey = viewModel.getMaskedCustomCredential(),
            onDismiss = { showCustomAiDialog = false },
            onRevokeKey = { viewModel.revokeCustomApiKey() },
            onSave = { label, url, model, apiKey ->
                viewModel.saveCustomApiProvider(label, url, model, apiKey)
                showCustomAiDialog = false
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Delete All Local Data?") },
            text = { Text("This permanently deletes all local Room tables, memories, projects, finance entries, audit logs, and Keystore tokens.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.wipeAllData()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CriticalRed)
                ) { Text("Delete Everything") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") } }
        )
    }

    exportedJson?.let { json ->
        AlertDialog(
            onDismissRequest = { viewModel.clearExportedJson() },
            title = { Text("Local Privacy Data Export") },
            text = { Text(json, style = MaterialTheme.typography.labelSmall) },
            confirmButton = { Button(onClick = { viewModel.clearExportedJson() }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private data class CustomAiPreset(
    val label: String,
    val url: String,
    val defaultModel: String
)

private val customAiPresets = listOf(
    CustomAiPreset("OpenAI", "https://api.openai.com/v1/chat/completions", "gpt-4o-mini"),
    CustomAiPreset("OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "openai/gpt-4o-mini"),
    CustomAiPreset("Groq", "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile"),
    CustomAiPreset("Together", "https://api.together.xyz/v1/chat/completions", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
    CustomAiPreset("Ollama (Local)", "http://10.0.2.2:11434/v1/chat/completions", "llama3.2"),
    CustomAiPreset("Custom", "https://", "")
)

@Composable
private fun CustomAiProviderDialog(
    initialLabel: String,
    initialUrl: String,
    initialModel: String,
    maskedExistingKey: String?,
    onDismiss: () -> Unit,
    onRevokeKey: () -> Unit,
    onSave: (label: String, url: String, model: String, apiKey: String) -> Unit
) {
    var providerLabel by remember { mutableStateOf(initialLabel) }
    var endpointUrl by remember { mutableStateOf(initialUrl) }
    var modelName by remember { mutableStateOf(initialModel) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom AI API Provider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Connect any OpenAI-compatible Chat Completions API. Keys are encrypted via Android Keystore (AES-256-GCM) and never logged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(customAiPresets) { preset ->
                        FilterChip(
                            selected = providerLabel.equals(preset.label, ignoreCase = true),
                            onClick = {
                                providerLabel = preset.label
                                if (preset.url != "https://") endpointUrl = preset.url
                                if (preset.defaultModel.isNotBlank()) modelName = preset.defaultModel
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = providerLabel,
                    onValueChange = { providerLabel = it },
                    label = { Text("Provider Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_ai_label_input")
                )
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("API Endpoint URL (HTTPS or Local)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_ai_url_input")
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_ai_model_input")
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(
                            if (maskedExistingKey != null) "API Key (leave blank to keep $maskedExistingKey)"
                            else "API Key (Bearer token)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showKey) "Hide API key" else "Show API key"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("custom_ai_key_input")
                )
                if (maskedExistingKey != null) {
                    TextButton(
                        onClick = onRevokeKey,
                        colors = ButtonDefaults.textButtonColors(contentColor = CriticalRed)
                    ) {
                        Text("Revoke Stored API Key")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(providerLabel, endpointUrl, modelName, apiKey) },
                enabled = endpointUrl.isNotBlank() && modelName.isNotBlank(),
                modifier = Modifier.testTag("custom_ai_save_btn")
            ) {
                Text("Save & Activate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
