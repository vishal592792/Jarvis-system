package com.example.jarvis.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jarvis.agents.FinanceCalculator
import com.example.jarvis.core.database.ContentItemEntity
import com.example.jarvis.ui.components.BentoCard
import com.example.jarvis.ui.components.EmptyWorkspaceCard
import com.example.jarvis.ui.components.JarvisScreenTopBar
import com.example.jarvis.ui.components.MetricBadge
import com.example.jarvis.ui.components.SectionHeader
import com.example.jarvis.ui.components.StatusPill
import com.example.jarvis.ui.components.formatTimestamp
import com.example.jarvis.ui.components.statusColorFor
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.WarmAmber
import java.util.UUID

@Composable
fun FinanceScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val summary by viewModel.financeSummary.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importFinanceCsv(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("finance_add_tx_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Log financial transaction")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            JarvisScreenTopBar(
                title = "05 • Finance Agent",
                subtitle = "Deterministic ledger • Read-only (no payments/trades)",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Deterministic Totals Card
                item {
                    BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricBadge("INCOME", FinanceCalculator.formatMoney(summary.totalIncomeMinor, summary.currency), VerifiedEmerald)
                            MetricBadge("EXPENSES", FinanceCalculator.formatMoney(summary.totalExpenseMinor, summary.currency), CriticalRed)
                            MetricBadge("NET", FinanceCalculator.formatMoney(summary.netBalanceMinor, summary.currency), MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain")) },
                                modifier = Modifier.weight(1f).testTag("finance_import_csv_btn")
                            ) {
                                Icon(Icons.Filled.UploadFile, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Import CSV")
                            }
                            OutlinedButton(
                                onClick = { showAddDialog = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("Log Entry") }
                        }
                        if (summary.duplicateCount > 0 || summary.missingFieldCount > 0) {
                            Spacer(Modifier.height(8.dp))
                            StatusPill(
                                "Audit Flags: ${summary.duplicateCount} duplicate(s), ${summary.missingFieldCount} missing-field row(s)",
                                WarmAmber
                            )
                        }
                    }
                }

                // Visual Analytics Bar Chart (Compose Canvas)
                if (summary.categoryExpenseMinor.isNotEmpty()) {
                    item {
                        SectionHeader("Spending Breakdown by Category")
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            val entries = summary.categoryExpenseMinor.entries.take(6).toList()
                            val maxVal = entries.maxOf { it.value }.coerceAtLeast(1L).toFloat()
                            val trackColor = MaterialTheme.colorScheme.surfaceVariant
                            entries.forEach { (category, amount) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(category, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        FinanceCalculator.formatMoney(amount, summary.currency),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                ) {
                                    drawRoundRect(
                                        color = trackColor,
                                        topLeft = Offset.Zero,
                                        size = size,
                                        cornerRadius = CornerRadius(8f, 8f)
                                    )
                                    val fraction = (amount / maxVal).coerceIn(0.05f, 1f)
                                    drawRoundRect(
                                        color = SignalOrange,
                                        topLeft = Offset.Zero,
                                        size = Size(size.width * fraction, size.height),
                                        cornerRadius = CornerRadius(8f, 8f)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }

                item { SectionHeader("Transactions (${transactions.size})") }

                if (transactions.isEmpty()) {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Filled.AccountBalanceWallet,
                            title = "No Financial Records Yet",
                            description = "Import a bank CSV statement (columns: date, description, amount, type, category, currency) or add an entry manually.",
                            actionLabel = "Import Bank CSV",
                            onAction = { csvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain")) }
                        )
                    }
                } else {
                    items(transactions, key = { it.id }) { tx ->
                        BentoCard(accentBorder = tx.isDuplicateFlag || tx.hasMissingFieldsFlag, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.description, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${tx.category} • ${formatTimestamp(tx.dateMs, settings.use24HourClock)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = (if (tx.type == "INCOME") "+" else "-") + FinanceCalculator.formatMoney(tx.amountMinorUnits, tx.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (tx.type == "INCOME") VerifiedEmerald else CriticalRed
                                )
                                IconButton(onClick = { viewModel.deleteTransaction(tx.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete transaction")
                                }
                            }
                            if (tx.isDuplicateFlag || tx.hasMissingFieldsFlag) {
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (tx.isDuplicateFlag) StatusPill("POSSIBLE DUPLICATE", WarmAmber)
                                    if (tx.hasMissingFieldsFlag) StatusPill("MISSING FIELDS", CriticalRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var desc by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf("USD") }
        var type by remember { mutableStateOf("EXPENSE") }
        var category by remember { mutableStateOf("Operations") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Log Financial Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("EXPENSE", "INCOME").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description / Merchant") }, singleLine = true)
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (e.g. 42.50)") }, singleLine = true)
                    OutlinedTextField(value = currency, onValueChange = { currency = it }, label = { Text("ISO Currency (USD, EUR, INR…)") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTransaction(desc, amount, currency, type, category, System.currentTimeMillis())
                    showAddDialog = false
                }) { Text("Save Entry") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ContentStudioScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    val items by viewModel.contentItems.collectAsStateWithLifecycle()
    var platformFilter by rememberSaveable { mutableStateOf("All") }
    var editingItem by remember { mutableStateOf<ContentItemEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val filtered = if (platformFilter == "All") items else items.filter { it.platform.equals(platformFilter, true) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("content_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create content item")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            JarvisScreenTopBar(
                title = "06 • Content Studio",
                subtitle = "Weekly calendar, hooks, scripts, captions & hashtags",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("All", "YouTube", "Instagram", "Facebook", "Custom")) { p ->
                            FilterChip(
                                selected = platformFilter == p,
                                onClick = { platformFilter = p },
                                label = { Text(p) }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Filled.MovieCreation,
                            title = "Content Calendar Empty",
                            description = "Draft video hooks, scripts, titles, descriptions, captions, and hashtags for YouTube, Instagram, Facebook, or custom channels.",
                            actionLabel = "Create Content Draft",
                            onAction = {
                                editingItem = null
                                showEditor = true
                            }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        BentoCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(item.platform, MaterialTheme.colorScheme.primary)
                                    StatusPill(item.status, statusColorFor(item.status))
                                }
                                Row {
                                    IconButton(onClick = {
                                        editingItem = item
                                        showEditor = true
                                    }) { Icon(Icons.Filled.Edit, contentDescription = "Edit content") }
                                    IconButton(onClick = { viewModel.duplicateContentItem(item) }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate content")
                                    }
                                    IconButton(onClick = { viewModel.deleteContentItem(item.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete content")
                                    }
                                }
                            }
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            if (item.hook.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Hook: ${item.hook}", style = MaterialTheme.typography.bodySmall, color = WarmAmber)
                            }
                            if (item.script.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(item.script, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                            }
                            if (item.hashtags.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(item.hashtags, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        val base = editingItem
        var platform by remember(base) { mutableStateOf(base?.platform ?: "YouTube") }
        var status by remember(base) { mutableStateOf(base?.status ?: "DRAFTING") }
        var title by remember(base) { mutableStateOf(base?.title ?: "") }
        var hook by remember(base) { mutableStateOf(base?.hook ?: "") }
        var script by remember(base) { mutableStateOf(base?.script ?: "") }
        var caption by remember(base) { mutableStateOf(base?.caption ?: "") }
        var hashtags by remember(base) { mutableStateOf(base?.hashtags ?: "") }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (base == null) "New Content Plan" else "Edit Content") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("YouTube", "Instagram", "Facebook", "Custom")) { p ->
                            FilterChip(selected = platform == p, onClick = { platform = p }, label = { Text(p) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("IDEA", "DRAFTING", "SCHEDULED", "PUBLISHED")) { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title / Topic") }, singleLine = true)
                    OutlinedTextField(value = hook, onValueChange = { hook = it }, label = { Text("Video Hook") })
                    OutlinedTextField(value = script, onValueChange = { script = it }, label = { Text("Script / Outline") }, minLines = 2)
                    OutlinedTextField(value = caption, onValueChange = { caption = it }, label = { Text("Caption / Description") })
                    OutlinedTextField(value = hashtags, onValueChange = { hashtags = it }, label = { Text("Hashtags") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveContentItem(
                        ContentItemEntity(
                            id = base?.id ?: UUID.randomUUID().toString(),
                            platform = platform,
                            title = title.trim(),
                            idea = title.trim(),
                            hook = hook.trim(),
                            script = script.trim(),
                            caption = caption.trim(),
                            description = caption.trim(),
                            hashtags = hashtags.trim(),
                            status = status,
                            scheduledDateMs = System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    showEditor = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
        )
    }
}
