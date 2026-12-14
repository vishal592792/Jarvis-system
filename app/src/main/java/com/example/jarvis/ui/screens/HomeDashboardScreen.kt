package com.example.jarvis.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.jarvis.agents.AgentIds
import com.example.jarvis.agents.CalendarAnalyzer
import com.example.jarvis.agents.FinanceCalculator
import com.example.jarvis.ui.components.BentoCard
import com.example.jarvis.ui.components.MetricBadge
import com.example.jarvis.ui.components.SectionHeader
import com.example.jarvis.ui.components.StatusPill
import com.example.jarvis.ui.components.agentIconFor
import com.example.jarvis.ui.components.formatTimestamp
import com.example.jarvis.ui.components.statusColorFor
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.WarmAmber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    viewModel: JarvisViewModel,
    onOpenCommandCenter: () -> Unit,
    onOpenAgent: (String) -> Unit,
    onOpenApprovals: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val emails by viewModel.emails.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val finance by viewModel.financeSummary.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val agentTasks by viewModel.agentTasks.collectAsStateWithLifecycle()

    val pendingApprovals = approvals.filter { it.status == "PENDING" }
    val importantEmails = emails.filter { it.isImportant }
    val activeProjects = projects.filter { it.status != "COMPLETED" }
    val pendingTasks = tasks.filter { it.status == "TODO" || it.status == "IN_PROGRESS" }
    val conflicts = CalendarAnalyzer.detectConflicts(events)

    val cal = Calendar.getInstance()
    val greeting = when (cal.get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val dateHeader = SimpleDateFormat("EEEE, MMMM d", Locale.US).format(Date())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_dashboard_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1 & 2. JARVIS Identity, Status, Current Date & Greeting
        item {
            BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.jarvis_app_icon_1797207508957),
                        contentDescription = stringResource(R.string.os_brand_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.os_brand_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$greeting • $dateHeader",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = if (viewModel.isOnline && !settings.forceOfflineMode) "ONLINE" else "OFFLINE",
                        color = if (viewModel.isOnline && !settings.forceOfflineMode) VerifiedEmerald else WarmAmber
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = stringResource(R.string.guardian_active_badge),
                        color = MaterialTheme.colorScheme.primary
                    )
                    StatusPill(
                        text = stringResource(R.string.production_local_badge),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 11. Pending Approvals Alert Tile (elevated when > 0)
        item {
            BentoCard(
                accentBorder = pendingApprovals.isNotEmpty(),
                onClick = onOpenApprovals,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_approvals_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (pendingApprovals.isNotEmpty()) Icons.Filled.PendingActions else Icons.Filled.GppGood,
                        contentDescription = null,
                        tint = if (pendingApprovals.isNotEmpty()) WarmAmber else VerifiedEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pendingApprovals.isNotEmpty()) {
                                "${pendingApprovals.size} Pending Human Approval(s)"
                            } else {
                                "Approval Queue Clear"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (pendingApprovals.isNotEmpty()) {
                                "Tap to inspect SHA-256 payload and approve or reject."
                            } else {
                                "Guardian enforces read-only defaults and explicit sign-off."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "${pendingApprovals.size}",
                        color = if (pendingApprovals.isNotEmpty()) WarmAmber else VerifiedEmerald
                    )
                }
            }
        }

        // 6. Morning Briefing Preview
        item {
            SectionHeader("Morning Briefing", "Open", onTrailingClick = { onOpenAgent(AgentIds.BRIEFING) })
            BentoCard(
                onClick = { onOpenAgent(AgentIds.BRIEFING) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_briefing_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricBadge("EVENTS", "${events.size}", MaterialTheme.colorScheme.primary)
                    MetricBadge("TASKS", "${pendingTasks.size}", WarmAmber)
                    MetricBadge("INBOX", "${importantEmails.size}", MaterialTheme.colorScheme.onSurface)
                    MetricBadge("CONFLICTS", "${conflicts.size}", if (conflicts.isEmpty()) VerifiedEmerald else CriticalRed)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (!settings.gmailConnected && !settings.calendarConnected && tasks.isEmpty()) {
                        "Connect Gmail & Calendar in Settings or add local tasks to populate your executive daily briefing."
                    } else {
                        "Live synthesis active across ${projects.size} project(s), ${events.size} schedule item(s), and ${emails.size} email(s)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 7 & 8. Bento Split Row: Today's Calendar + Important Inbox
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoCard(
                    onClick = { onOpenAgent(AgentIds.CALENDAR) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_calendar_card")
                ) {
                    Text("TODAY'S CALENDAR", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    val nextEvent = events.firstOrNull()
                    if (nextEvent == null) {
                        Text("No events", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (settings.calendarConnected) "Schedule is clear" else "Calendar not connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    } else {
                        Text(
                            nextEvent.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            formatTimestamp(nextEvent.startTimeMs, settings.use24HourClock),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                BentoCard(
                    onClick = { onOpenAgent(AgentIds.EMAIL) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_inbox_card")
                ) {
                    Text("PRIORITY INBOX", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    val topMail = importantEmails.firstOrNull() ?: emails.firstOrNull()
                    if (topMail == null) {
                        Text("0 messages", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (settings.gmailConnected) "Tap to sync inbox" else "Gmail read-only ready",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    } else {
                        Text(
                            topMail.subject,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            topMail.sender,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 9 & 10. Bento Split Row: Active Projects + Finance Summary
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoCard(
                    onClick = { onOpenAgent(AgentIds.BUSINESS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_projects_card")
                ) {
                    Text("ACTIVE PROJECTS", style = MaterialTheme.typography.labelSmall, color = WarmAmber)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${activeProjects.size} Active",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${pendingTasks.size} pending task(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                BentoCard(
                    onClick = { onOpenAgent(AgentIds.FINANCE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_finance_card")
                ) {
                    Text("FINANCE PULSE", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (finance.transactionCount == 0) "No ledger" else FinanceCalculator.formatMoney(finance.netBalanceMinor, finance.currency),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (finance.transactionCount == 0) "Import CSV or log entry" else "${finance.transactionCount} deterministic entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 5. Ten Specialized Agent Cards Rail
        item {
            SectionHeader("Ten Specialized Agents", "Command", onTrailingClick = onOpenCommandCenter)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(viewModel.allAgentDefinitions(), key = { it.metadata.id }) { agent ->
                    val enabled = agent.metadata.isMandatorySecurityAgent || agent.metadata.id !in settings.disabledAgents
                    val taskCount = agentTasks.count { it.agentId == agent.metadata.id }
                    BentoCard(
                        accentBorder = agent.metadata.isMandatorySecurityAgent,
                        onClick = { onOpenAgent(agent.metadata.id) },
                        modifier = Modifier
                            .width(168.dp)
                            .testTag("dashboard_agent_card_${agent.metadata.codeNumber}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = agentIconFor(agent.metadata.id),
                                contentDescription = agent.metadata.name,
                                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "AG-${agent.metadata.codeNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = agent.metadata.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = agent.metadata.roleTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (enabled) "$taskCount runs • Ready" else "Disabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (enabled) VerifiedEmerald else CriticalRed
                        )
                    }
                }
            }
        }

        // 13. System Connection Status
        item {
            SectionHeader("System Connection Status", "Configure", onTrailingClick = onOpenSettings)
            BentoCard(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                ConnectionStatusRow("AI Provider", settings.aiProviderMode.label, VerifiedEmerald)
                Spacer(Modifier.height(8.dp))
                ConnectionStatusRow(
                    "Gmail (Read-Only)",
                    if (settings.gmailConnected) "Connected (${settings.gmailAccountEmail})" else "Disconnected",
                    if (settings.gmailConnected) VerifiedEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                ConnectionStatusRow(
                    "Google Calendar (Read-Only)",
                    if (settings.calendarConnected) "Connected (${settings.calendarAccountEmail})" else "Disconnected",
                    if (settings.calendarConnected) VerifiedEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                ConnectionStatusRow("Guardian Policy Engine", "Active & Immutable", MaterialTheme.colorScheme.primary)
            }
        }

        // 12. Recent Activity
        item {
            SectionHeader("Recent Activity", "Audit Log", onTrailingClick = onOpenAuditLog)
            BentoCard(onClick = onOpenAuditLog, modifier = Modifier.fillMaxWidth()) {
                if (auditLogs.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, tint = VerifiedEmerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Audit log active. Every command, approval, and policy check will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    auditLogs.take(4).forEachIndexed { idx, log ->
                        if (idx > 0) Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColorFor(log.severity))
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${log.eventType} • ${formatTimestamp(log.timestampMs, settings.use24HourClock)}",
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
}

@Composable
private fun ConnectionStatusRow(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
