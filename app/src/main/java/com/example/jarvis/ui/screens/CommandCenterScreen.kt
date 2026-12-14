package com.example.jarvis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.jarvis.agents.AgentRegistry
import com.example.jarvis.ui.components.BentoCard
import com.example.jarvis.ui.components.JarvisScreenTopBar
import com.example.jarvis.ui.components.SectionHeader
import com.example.jarvis.ui.components.StatusPill
import com.example.jarvis.ui.components.formatTimestamp
import com.example.jarvis.ui.components.statusColorFor
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.WarmAmber

private val suggestedCommands = listOf(
    "Give me my morning briefing.",
    "Summarize my important emails and tell me what I need to do today.",
    "What meetings do I have today?",
    "Show pending project tasks.",
    "Calculate my monthly expenses.",
    "Create a weekly YouTube content plan.",
    "Remember that my preferred working hours are 10 AM to 6 PM."
)

@Composable
fun CommandCenterScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenApprovals: () -> Unit
) {
    val live by viewModel.orchestrationState.collectAsStateWithLifecycle()
    val history by viewModel.commandRuns.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var commandText by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = stringResource(R.string.command_center_title),
            subtitle = "Multi-Agent Orchestrator • Max 10 tasks • 3 parallel",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Large Command Input Card
            item {
                BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        label = { Text("Enter multi-agent command") },
                        placeholder = { Text("e.g., Give me my morning briefing") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("command_center_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onOpenVoice,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("command_center_voice_btn")
                        ) {
                            Icon(Icons.Filled.Mic, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Voice")
                        }

                        if (live.isRunning) {
                            Button(
                                onClick = { viewModel.cancelActiveCommand() },
                                colors = ButtonDefaults.buttonColors(containerColor = CriticalRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("command_center_cancel_btn")
                            ) {
                                Icon(Icons.Filled.Cancel, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel Execution")
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (commandText.isNotBlank()) {
                                        viewModel.submitCommand(commandText, "TEXT")
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("command_center_execute_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Execute Command")
                            }
                        }
                    }
                }
            }

            // Suggested Commands
            item {
                SectionHeader("Suggested Commands")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestedCommands) { suggestion ->
                        SuggestionChip(
                            onClick = {
                                commandText = suggestion
                                viewModel.submitCommand(suggestion, "TEXT")
                            },
                            label = { Text(suggestion, maxLines = 1) }
                        )
                    }
                }
            }

            // Active Orchestration Progress & Agent Task Pipeline
            if (live.isRunning || live.activeTasks.isNotEmpty() || live.combinedResponse.isNotBlank()) {
                item {
                    SectionHeader("Agent Execution Pipeline")
                    BentoCard(accentBorder = live.isRunning, modifier = Modifier.fillMaxWidth()) {
                        if (live.isRunning) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        live.activeTasks.forEach { task ->
                            val agentName = AgentRegistry.byId(task.agentId)?.metadata?.name ?: task.agentId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(agentName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        "Retries: ${task.retryCount}/2" + (task.errorMessage?.let { " • $it" } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(task.status, statusColorFor(task.status))
                            }
                        }

                        if (!live.providerNotice.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = live.providerNotice.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmAmber
                            )
                        }

                        if (live.combinedResponse.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("COMBINED RESPONSE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                IconButton(
                                    onClick = { viewModel.speakText(live.combinedResponse) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak response", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                text = live.combinedResponse,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (live.activeTasks.any { it.status == "WAITING_FOR_APPROVAL" }) {
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = onOpenApprovals, modifier = Modifier.fillMaxWidth()) {
                                    Text("Review in Approval Center")
                                }
                            }
                        }
                    }
                }
            }

            // Command History
            item {
                SectionHeader("Command History (${history.size})")
            }
            if (history.isEmpty()) {
                item {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No commands executed yet. Tap any suggested command above or type your own.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(history.take(20), key = { it.id }) { run ->
                    BentoCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { commandText = run.rawCommand }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = run.rawCommand,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(run.status, statusColorFor(run.status))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${run.source} • ${run.providerUsed} • ${formatTimestamp(run.startedAtMs, settings.use24HourClock)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (run.combinedResponse.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = run.combinedResponse,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
