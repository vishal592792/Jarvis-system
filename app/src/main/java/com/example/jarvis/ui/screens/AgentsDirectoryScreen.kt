package com.example.jarvis.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jarvis.ui.components.BentoCard
import com.example.jarvis.ui.components.JarvisScreenTopBar
import com.example.jarvis.ui.components.StatusPill
import com.example.jarvis.ui.components.agentIconFor
import com.example.jarvis.ui.components.formatTimestamp
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.VerifiedEmerald

@Composable
fun AgentsDirectoryScreen(
    viewModel: JarvisViewModel,
    onOpenAgent: (String) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val agentTasks by viewModel.agentTasks.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "Specialized Agents (10)",
            subtitle = "Strict permission boundaries • Immutable Guardian oversight"
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("agents_directory_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(viewModel.allAgentDefinitions(), key = { it.metadata.id }) { agent ->
                val meta = agent.metadata
                val isEnabled = meta.isMandatorySecurityAgent || meta.id !in settings.disabledAgents
                val runs = agentTasks.filter { it.agentId == meta.id }
                val lastRun = runs.firstOrNull()?.completedAtMs ?: runs.firstOrNull()?.startedAtMs

                BentoCard(
                    accentBorder = meta.isMandatorySecurityAgent,
                    onClick = { onOpenAgent(meta.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_directory_card_${meta.codeNumber}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = agentIconFor(meta.id),
                            contentDescription = meta.name,
                            tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${meta.codeNumber} • ${meta.name}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = meta.roleTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        StatusPill(
                            text = if (isEnabled) "ACTIVE" else "DISABLED",
                            color = if (isEnabled) VerifiedEmerald else CriticalRed
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = meta.shortDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Restriction: ${meta.permissionRestrictions.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Tasks executed: ${runs.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (lastRun != null) "Last: ${formatTimestamp(lastRun, settings.use24HourClock)}" else "No activity yet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onOpenAgent(meta.id) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_agent_btn_${meta.codeNumber}")
                        ) {
                            Text("Open Agent")
                        }
                    }
                }
            }
        }
    }
}
