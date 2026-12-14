package com.example.jarvis.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jarvis.agents.CalendarAnalyzer
import com.example.jarvis.agents.FinanceCalculator
import com.example.jarvis.core.database.MemoryEntity
import com.example.jarvis.ui.components.BentoCard
import com.example.jarvis.ui.components.EmptyWorkspaceCard
import com.example.jarvis.ui.components.JarvisScreenTopBar
import com.example.jarvis.ui.components.SectionHeader
import com.example.jarvis.ui.components.StatusPill
import com.example.jarvis.ui.components.formatTimestamp
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.WarmAmber

@Composable
fun MorningBriefingScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val emails by viewModel.emails.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val finance by viewModel.financeSummary.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()

    val pendingApprovals = approvals.filter { it.status == "PENDING" }
    val pendingTasks = tasks.filter { it.status == "TODO" || it.status == "IN_PROGRESS" }
    val conflicts = CalendarAnalyzer.detectConflicts(events)

    val missingSources = buildList {
        if (!settings.gmailConnected) add("Gmail (disconnected)")
        if (!settings.calendarConnected) add("Google Calendar (disconnected)")
        if (finance.transactionCount == 0) add("Finance Ledger (no CSV or manual entries)")
    }

    val priorities = buildList {
        if (pendingApprovals.isNotEmpty()) add("Review ${pendingApprovals.size} pending action(s) in Approval Center.")
        if (conflicts.isNotEmpty()) add("Resolve ${conflicts.size} schedule overlap(s) in Calendar.")
        pendingTasks.take(3 - size).forEach { add("Complete [${it.priority}] ${it.title}") }
        if (size < 3 && !settings.gmailConnected) add("Connect read-only Gmail & Calendar in Settings.")
        if (size < 3 && projects.isEmpty()) add("Create your first active project in Business Agent.")
        if (size < 3) add("Maintain personal preferences in Memory Vault (${memories.size} approved).")
    }.take(3)

    val speakScript = buildString {
        append("Morning intelligence briefing. ")
        append("You have ${events.size} calendar events, ${pendingTasks.size} pending tasks, and ${pendingApprovals.size} pending approvals. ")
        append("Top priorities: ${priorities.joinToString(". ")}.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "07 • Morning Briefing",
            subtitle = "Unified daily intelligence across all verified local sources",
            onBack = onBack,
            actions = {
                IconButton(onClick = { viewModel.speakText(speakScript) }) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak briefing", tint = MaterialTheme.colorScheme.primary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top 3 Recommended Priorities
            item {
                SectionHeader("Three Recommended Priorities")
                BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                    priorities.forEachIndexed { idx, p ->
                        Row(modifier = Modifier.padding(vertical = 4.dp)) {
                            StatusPill("P${idx + 1}", MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(p, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Unavailable / Stale Sources Transparency
            if (missingSources.isNotEmpty()) {
                item {
                    SectionHeader("Unavailable or Disconnected Sources")
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        missingSources.forEach { src ->
                            Text("• $src", style = MaterialTheme.typography.bodySmall, color = WarmAmber)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenSettings) { Text("Configure Integrations") }
                    }
                }
            }

            item {
                SectionHeader("Cross-Agent Snapshot")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    BriefingLine("Schedule", "${events.size} event(s) • ${conflicts.size} conflict(s)")
                    BriefingLine("Inbox", if (settings.gmailConnected) "${emails.count { it.isImportant }} important / ${emails.size} synced" else "Not connected")
                    BriefingLine("Projects & Tasks", "${projects.size} project(s) • ${pendingTasks.size} pending task(s)")
                    BriefingLine("Finance", if (finance.transactionCount > 0) "Net ${FinanceCalculator.formatMoney(finance.netBalanceMinor, finance.currency)}" else "No records")
                    BriefingLine("Approved Memory", "${memories.size} verified personal fact(s)")
                }
            }

            item {
                Button(
                    onClick = { viewModel.submitCommand("Give me my morning briefing.", "TEXT") },
                    modifier = Modifier.fillMaxWidth().testTag("run_briefing_orchestrator_btn")
                ) {
                    Text("Run Full Orchestrated Briefing")
                }
            }
        }
    }
}

@Composable
private fun BriefingLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun MemoryVaultScreen(
    viewModel: JarvisViewModel,
    onBack: (() -> Unit)? = null
) {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var search by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }

    val categories = listOf("All", "Preference", "Personal Fact", "Work", "Schedule")
    val filtered = memories.filter { m ->
        (categoryFilter == "All" || m.category.equals(categoryFilter, true)) &&
            (search.isBlank() || m.fact.contains(search, true) || m.source.contains(search, true))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("memory_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Propose personal memory")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            JarvisScreenTopBar(
                title = "08 • Memory Vault",
                subtitle = "Local Room SQLite • User-approved facts only • Secrets blocked",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search approved memories") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("memory_search_input")
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            FilterChip(selected = categoryFilter == cat, onClick = { categoryFilter = cat }, label = { Text(cat) })
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Filled.Memory,
                            title = "Memory Vault Empty",
                            description = "Project Jarvis never auto-saves conversations or secrets. Tap + or say 'Remember that...' to submit a fact for explicit approval.",
                            actionLabel = "Request Memory Save",
                            onAction = { showAddDialog = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { mem ->
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(mem.category, MaterialTheme.colorScheme.primary)
                                Row {
                                    IconButton(onClick = { editingMemory = mem }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit memory")
                                    }
                                    IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete memory permanently")
                                    }
                                }
                            }
                            Text(mem.fact, style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Origin: ${mem.source} • Saved ${formatTimestamp(mem.createdAtMs, settings.use24HourClock)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (mem.revisionHistory.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "History: ${mem.revisionHistory}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var fact by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Preference") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Request Memory Save") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fact,
                        onValueChange = { fact = it },
                        label = { Text("Personal fact or preference") },
                        placeholder = { Text("e.g., My preferred working hours are 10 AM to 6 PM") }
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Preference", "Personal Fact", "Work", "Schedule")) { c ->
                            FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                        }
                    }
                    Text(
                        "Guardian blocks passwords, API keys, and tokens, and routes this request to Approval Center before saving.",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmAmber
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (fact.isNotBlank()) {
                        viewModel.requestMemorySave(fact, category, "Memory Vault")
                        showAddDialog = false
                    }
                }) { Text("Queue Approval") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    editingMemory?.let { mem ->
        var fact by remember(mem.id) { mutableStateOf(mem.fact) }
        var category by remember(mem.id) { mutableStateOf(mem.category) }
        AlertDialog(
            onDismissRequest = { editingMemory = null },
            title = { Text("Edit Approved Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = fact, onValueChange = { fact = it }, label = { Text("Fact") })
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.editMemory(mem, fact, category)
                    editingMemory = null
                }) { Text("Save Changes") }
            },
            dismissButton = { TextButton(onClick = { editingMemory = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun VoiceCenterScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit,
    onOpenCommandCenter: () -> Unit
) {
    val context = LocalContext.current
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveOrch by viewModel.orchestrationState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startPushToTalk()
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.setUploadedAudio(uri.lastPathSegment ?: "audio_recording")
        }
    }

    val pulseAnim = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseAnim.animateFloat(
        initialValue = 1f,
        targetValue = if (voiceState.isRecording) 1.12f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "09 • Voice Center",
            subtitle = "Push-to-Talk only • Never continuously records",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Push-to-Talk Core Card
            item {
                BentoCard(accentBorder = voiceState.isRecording, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        StatusPill(
                            text = if (voiceState.isRecording) "RECORDING LIVE" else "MIC IDLE • TAP TO SPEAK",
                            color = if (voiceState.isRecording) CriticalRed else VerifiedEmerald
                        )
                        Spacer(Modifier.height(18.dp))
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(
                                    if (voiceState.isRecording) CriticalRed else MaterialTheme.colorScheme.primary
                                )
                                .border(3.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable {
                                    if (voiceState.isRecording) {
                                        viewModel.stopPushToTalk()
                                    } else {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) viewModel.startPushToTalk()
                                        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                                .testTag("voice_ptt_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (voiceState.isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = if (voiceState.isRecording) "Stop recording" else "Start push-to-talk",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (voiceState.partialTranscript.isNotBlank()) voiceState.partialTranscript else voiceState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier.testTag("voice_upload_audio_btn")
                        ) {
                            Icon(Icons.Filled.AudioFile, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Load Audio Recording")
                        }
                    }
                }
            }

            // Editable Transcript Review & Confirmation
            item {
                SectionHeader("Transcript Review & Command Confirmation")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = voiceState.transcript,
                        onValueChange = { viewModel.updateVoiceTranscript(it) },
                        label = { Text("Recognized command (editable)") },
                        placeholder = { Text("Say or type: \"Give me today's briefing\"") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("voice_transcript_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (voiceState.transcript.isNotBlank()) {
                                    viewModel.submitCommand(voiceState.transcript, "VOICE")
                                    onOpenCommandCenter()
                                }
                            },
                            enabled = voiceState.transcript.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("voice_route_command_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Confirm & Route")
                        }
                        OutlinedButton(
                            onClick = {
                                val text = liveOrch.combinedResponse.ifBlank { voiceState.transcript }
                                if (text.isNotBlank()) viewModel.speakText(text)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Speak")
                        }
                    }
                }
            }

            // TTS Preferences
            item {
                SectionHeader("Text-to-Speech Preferences")
                BentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Speech Speed: ${"%.1fx".format(settings.ttsSpeechRate)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = settings.ttsSpeechRate,
                        onValueChange = { viewModel.updateVoiceSettings(it, settings.autoSpeakResponses, settings.ttsVoiceName) },
                        valueRange = 0.6f..1.8f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-speak orchestrator results", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.autoSpeakResponses,
                            onCheckedChange = { viewModel.updateVoiceSettings(settings.ttsSpeechRate, it, settings.ttsVoiceName) }
                        )
                    }
                }
            }
        }
    }
}
