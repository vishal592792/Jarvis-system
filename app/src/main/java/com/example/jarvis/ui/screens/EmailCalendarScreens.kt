package com.example.jarvis.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jarvis.agents.CalendarAnalyzer
import com.example.jarvis.core.database.EmailEntity
import com.example.jarvis.core.network.GoogleOAuthManager
import com.example.jarvis.core.network.OAuthStartOutcome
import com.example.jarvis.core.network.WorkspaceService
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun InboxScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    val emails by viewModel.emails.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("All") }
    var showConnectDialog by remember { mutableStateOf(false) }
    var draftEmail by remember { mutableStateOf<EmailEntity?>(null) }

    val filtered = emails.filter { msg ->
        val matchesCat = when (selectedFilter) {
            "Important" -> msg.isImportant
            "All" -> true
            else -> msg.category.equals(selectedFilter, ignoreCase = true)
        }
        val matchesQuery = searchQuery.isBlank() ||
            msg.subject.contains(searchQuery, true) ||
            msg.sender.contains(searchQuery, true) ||
            msg.snippet.contains(searchQuery, true)
        matchesCat && matchesQuery
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "01 • Email Agent",
            subtitle = if (settings.gmailConnected) "Read-Only • ${settings.gmailAccountEmail}" else "Disconnected • Read-Only Default",
            onBack = onBack,
            actions = {
                if (settings.gmailConnected) {
                    IconButton(
                        onClick = { viewModel.syncGmail() },
                        enabled = !isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("gmail_sync_btn")
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync Gmail", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                BentoCard(accentBorder = !settings.gmailConnected, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Gmail API v1 Integration", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (settings.gmailConnected) {
                                    "Connected (${settings.gmailAccountEmail}) • Send ${if (settings.gmailSendEnabled) "Opt-In (Approval Required)" else "Disabled"}"
                                } else {
                                    "Scope: gmail.readonly • Never sends during setup"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (settings.gmailConnected) {
                            OutlinedButton(onClick = { viewModel.disconnectGmail() }) { Text("Disconnect") }
                        } else {
                            Button(
                                onClick = { showConnectDialog = true },
                                modifier = Modifier.testTag("connect_gmail_btn")
                            ) { Text("Connect") }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search emails, senders, or subjects") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("email_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("All", "Important", "Primary", "Updates", "Promotions")) { cat ->
                        FilterChip(
                            selected = selectedFilter == cat,
                            onClick = { selectedFilter = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyWorkspaceCard(
                        icon = Icons.Filled.Email,
                        title = if (settings.gmailConnected) "No Matching Messages" else "Gmail Not Connected",
                        description = if (settings.gmailConnected) {
                            "Tap Sync in the top bar to fetch read-only threads from your Gmail inbox."
                        } else {
                            "Connect your Gmail account using read-only OAuth to summarize conversations, extract deadlines, and generate local reply drafts."
                        },
                        actionLabel = if (settings.gmailConnected) "Sync Inbox" else "Connect Read-Only Gmail",
                        onAction = { if (settings.gmailConnected) viewModel.syncGmail() else showConnectDialog = true }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { email ->
                    BentoCard(accentBorder = email.isImportant, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = email.sender,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatTimestamp(email.receivedAtMs, settings.use24HourClock),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(email.subject, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text(email.summary.ifBlank { email.snippet }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (email.extractedTasks.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            StatusPill("Extracted: ${email.extractedTasks.take(48)}", WarmAmber)
                        }
                        if (email.sourceUrl.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Source: ${email.sourceUrl}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { draftEmail = email }) {
                                Text(if (email.replyDraft.isBlank()) "Draft Reply" else "Edit Draft")
                            }
                            if (email.replyDraft.isNotBlank()) {
                                Button(
                                    onClick = { viewModel.requestSendEmail(email, email.replyDraft) },
                                    enabled = settings.gmailSendEnabled
                                ) {
                                    Text(if (settings.gmailSendEnabled) "Queue Send" else "Send Disabled")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectDialog) {
        OAuthConnectDialog(
            service = WorkspaceService.GMAIL,
            title = "Connect Gmail (Read-Only)",
            scopeNote = "Scope: https://www.googleapis.com/auth/gmail.readonly\nEncrypted at rest in Android Keystore. Sending remains disabled.",
            onDismiss = { showConnectDialog = false },
            onConfirm = { account, token ->
                viewModel.connectGmail(account, token)
                showConnectDialog = false
            }
        )
    }

    draftEmail?.let { email ->
        var text by remember(email.id) {
            mutableStateOf(
                email.replyDraft.ifBlank {
                    "Hi,\n\nThank you for your message regarding \"${email.subject}\". I have reviewed it and will follow up shortly.\n\nBest regards"
                }
            )
        }
        AlertDialog(
            onDismissRequest = { draftEmail = null },
            title = { Text("Local Reply Draft") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("To: ${email.sender}", style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Saved locally only. Outbound sending requires Settings opt-in + Guardian human approval.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveReplyDraft(email, text)
                    draftEmail = null
                }) { Text("Save Draft") }
            },
            dismissButton = {
                TextButton(onClick = { draftEmail = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun CalendarScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var viewRange by rememberSaveable { mutableStateOf("Daily") }
    var showConnectDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val conflicts = remember(events) { CalendarAnalyzer.detectConflicts(events) }
    val freeSlots = remember(events, settings.timeZoneId) {
        CalendarAnalyzer.findFreeSlotsForDay(events, now, timeZoneId = settings.timeZoneId)
    }

    val rangeEndMs = when (viewRange) {
        "Daily" -> now + 24L * 3600_000L
        "Weekly" -> now + 7L * 24L * 3600_000L
        else -> now + 30L * 24L * 3600_000L
    }
    val rangeStartMs = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
    }.timeInMillis
    val visibleEvents = events.filter { it.endTimeMs >= rangeStartMs && it.startTimeMs <= rangeEndMs }
    val timeFmt = SimpleDateFormat(if (settings.use24HourClock) "HH:mm" else "h:mm a", Locale.US)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("calendar_add_event_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Queue new calendar event")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            JarvisScreenTopBar(
                title = "02 • Calendar Agent",
                subtitle = "TZ: ${settings.timeZoneId} • ${if (settings.calendarConnected) "Read-Only Synced" else "Local Schedule"}",
                onBack = onBack,
                actions = {
                    if (settings.calendarConnected) {
                        IconButton(
                            onClick = { viewModel.syncCalendar() },
                            enabled = !isBusy,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync Calendar", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Google Calendar API v3", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (settings.calendarConnected) "Connected (${settings.calendarAccountEmail})" else "Read-only OAuth default",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (settings.calendarConnected) {
                                OutlinedButton(onClick = { viewModel.disconnectCalendar() }) { Text("Disconnect") }
                            } else {
                                Button(onClick = { showConnectDialog = true }) { Text("Connect") }
                            }
                        }
                    }
                }

                // Daily / Weekly / Monthly view tabs
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Daily", "Weekly", "Monthly").forEach { mode ->
                            FilterChip(
                                selected = viewRange == mode,
                                onClick = { viewRange = mode },
                                label = { Text(mode) }
                            )
                        }
                    }
                }

                // Conflict Alert Banner
                if (conflicts.isNotEmpty()) {
                    item {
                        BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, null, tint = CriticalRed, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${conflicts.size} Scheduling Conflict(s) Detected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CriticalRed
                                )
                            }
                            conflicts.take(2).forEach { c ->
                                Text(
                                    "• '${c.first.title}' overlaps '${c.second.title}'",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Free-Time Identification
                item {
                    SectionHeader("Today's Free-Time Blocks (09:00–18:00)")
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        if (freeSlots.isEmpty()) {
                            Text("No 30+ minute free slots remaining in today's work window.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(freeSlots) { slot ->
                                    StatusPill("${timeFmt.format(Date(slot.startMs))} – ${timeFmt.format(Date(slot.endMs))}", VerifiedEmerald)
                                }
                            }
                        }
                    }
                }

                item { SectionHeader("$viewRange Events (${visibleEvents.size})") }

                if (visibleEvents.isEmpty()) {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Filled.CalendarMonth,
                            title = "No Events in $viewRange View",
                            description = "Connect Google Calendar for read-only sync or tap + to request a new event through Guardian approval.",
                            actionLabel = "Request New Event",
                            onAction = { showCreateDialog = true }
                        )
                    }
                } else {
                    items(visibleEvents, key = { it.id }) { ev ->
                        BentoCard(accentBorder = ev.hasConflict, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (ev.isAllDay) "All-day • ${ev.timeZoneId}" else "${formatTimestamp(ev.startTimeMs, settings.use24HourClock)} – ${timeFmt.format(Date(ev.endTimeMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (ev.source == "LOCAL") {
                                    IconButton(onClick = { viewModel.deleteCalendarEvent(ev.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete event", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            if (ev.location.isNotBlank()) {
                                Text("Location: ${ev.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (ev.description.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(ev.description, style = MaterialTheme.typography.bodySmall)
                            }
                            if (ev.hasConflict) {
                                Spacer(Modifier.height(6.dp))
                                StatusPill("CONFLICT", CriticalRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectDialog) {
        OAuthConnectDialog(
            service = WorkspaceService.CALENDAR,
            title = "Connect Google Calendar (Read-Only)",
            scopeNote = "Scope: https://www.googleapis.com/auth/calendar.readonly\nEncrypted at rest in Android Keystore. Modifications disabled by default.",
            onDismiss = { showConnectDialog = false },
            onConfirm = { account, token ->
                viewModel.connectCalendar(account, token)
                showConnectDialog = false
            }
        )
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var isAllDay by remember { mutableStateOf(false) }
        var hoursFromNow by remember { mutableStateOf("2") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Request Calendar Event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Event title") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Agenda / Meeting prep notes") })
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location / Link") }, singleLine = true)
                    OutlinedTextField(value = hoursFromNow, onValueChange = { hoursFromNow = it }, label = { Text("Starts in (hours from now)") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isAllDay, onCheckedChange = { isAllDay = it })
                        Text("All-day event", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "Routed to Guardian & Approval Center before saving.",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmAmber
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) {
                        val offsetHrs = hoursFromNow.toLongOrNull()?.coerceIn(0, 720) ?: 1L
                        val start = System.currentTimeMillis() + offsetHrs * 3600_000L
                        viewModel.requestCreateCalendarEvent(title, desc, start, start + 3600_000L, isAllDay, location)
                        showCreateDialog = false
                    }
                }) { Text("Queue Approval") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun OAuthConnectDialog(
    service: WorkspaceService,
    title: String,
    scopeNote: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val context = LocalContext.current
    var email by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var showManualFields by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var isAuthorizing by remember { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        isAuthorizing = false
        GoogleOAuthManager.parseConsentResult(context, activityResult.resultCode, activityResult.data)
            .onSuccess { (accountEmail, accessToken) ->
                onConfirm(accountEmail, accessToken)
            }
            .onFailure { err ->
                authError = err.message ?: "Google OAuth consent failed."
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(scopeNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = {
                        isAuthorizing = true
                        authError = null
                        GoogleOAuthManager.requestReadOnlyAuthorization(context, service) { outcome ->
                            when (outcome) {
                                is OAuthStartOutcome.AlreadyAuthorized -> {
                                    isAuthorizing = false
                                    onConfirm(outcome.accountEmail, outcome.accessToken)
                                }
                                is OAuthStartOutcome.NeedsConsent -> {
                                    consentLauncher.launch(outcome.intentSenderRequest)
                                }
                                is OAuthStartOutcome.Error -> {
                                    isAuthorizing = false
                                    authError = outcome.message
                                    showManualFields = true
                                }
                            }
                        }
                    },
                    enabled = !isAuthorizing,
                    modifier = Modifier.fillMaxWidth().testTag("google_oauth_authorize_btn")
                ) {
                    Text(if (isAuthorizing) "Authorizing with Google…" else "Continue with Google (${service.displayName})")
                }

                if (!authError.isNullOrBlank()) {
                    Text(authError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = CriticalRed)
                }

                TextButton(
                    onClick = { showManualFields = !showManualFields },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (showManualFields) "Hide Manual OAuth Token" else "Or enter OAuth2 Access Token manually")
                }

                if (showManualFields) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Google Account Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("OAuth2 Access Token (Read-Only)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (showManualFields) {
                Button(
                    onClick = { onConfirm(email, token) },
                    enabled = token.trim().length >= 16
                ) { Text("Save to Keystore") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
