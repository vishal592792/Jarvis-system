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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

@Composable
fun ResearchScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    val reports by viewModel.researchReports.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var permittedUrl by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        JarvisScreenTopBar(
            title = "03 • Research Agent",
            subtitle = "Permitted HTTPS sources only • Prompt-injection sanitized",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                BentoCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Research question") },
                        placeholder = { Text("What would you like to verify?") },
                        modifier = Modifier.fillMaxWidth().testTag("research_query_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = permittedUrl,
                        onValueChange = { permittedUrl = it },
                        label = { Text("Permitted HTTPS source URL (optional)") },
                        placeholder = { Text("https://developer.android.com/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("research_url_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.runResearch(query, permittedUrl)
                            query = ""
                            permittedUrl = ""
                        },
                        enabled = !isBusy && query.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("research_run_btn")
                    ) {
                        Text(if (isBusy) "Fetching & Sanitizing…" else "Run Verified Research")
                    }
                }
            }

            if (reports.isEmpty()) {
                item {
                    EmptyWorkspaceCard(
                        icon = Icons.Filled.Search,
                        title = "No Research Dossiers Yet",
                        description = "Submit a question and optional permitted HTTPS source above. Embedded instructions inside web pages are neutralized automatically."
                    )
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(report.query, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.deleteResearchReport(report.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete report")
                            }
                        }
                        Text(
                            formatTimestamp(report.createdAtMs, settings.use24HourClock),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (report.injectionNeutralized) {
                            Spacer(Modifier.height(6.dp))
                            StatusPill("EMBEDDED PROMPT INJECTION NEUTRALIZED", CriticalRed)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Summary", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(report.summary, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        Text("Verified Findings", style = MaterialTheme.typography.labelMedium, color = VerifiedEmerald)
                        Text(report.verifiedFindings, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        Text("Assumptions vs Missing Info", style = MaterialTheme.typography.labelMedium, color = WarmAmber)
                        Text("${report.assumptions}\nMissing: ${report.missingInfo}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectsScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf("Tasks") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showTaskDialog by remember { mutableStateOf(false) }

    val filteredTasks = if (statusFilter == "ALL") tasks else tasks.filter { it.status == statusFilter }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (activeTab == "Projects") showProjectDialog = true else showTaskDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("projects_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add project or task")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            JarvisScreenTopBar(
                title = "04 • Business & Projects",
                subtitle = "${projects.size} projects • ${tasks.size} tasks",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Tasks", "Projects").forEach { tab ->
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                label = { Text(tab) }
                            )
                        }
                    }
                }

                if (activeTab == "Tasks") {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("ALL", "TODO", "IN_PROGRESS", "COMPLETED", "ON_HOLD")) { status ->
                                FilterChip(
                                    selected = statusFilter == status,
                                    onClick = { statusFilter = status },
                                    label = { Text(status.replace("_", " ")) }
                                )
                            }
                        }
                    }
                    if (filteredTasks.isEmpty()) {
                        item {
                            EmptyWorkspaceCard(
                                icon = Icons.Filled.Folder,
                                title = "No Tasks in View",
                                description = "Tap + to create a local project task with priority and status tracking.",
                                actionLabel = "Create Task",
                                onAction = { showTaskDialog = true }
                            )
                        }
                    } else {
                        items(filteredTasks, key = { it.id }) { task ->
                            val projectName = projects.find { it.id == task.projectId }?.name
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(task.title, style = MaterialTheme.typography.titleSmall)
                                        if (!projectName.isNullOrBlank()) {
                                            Text("Project: $projectName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    IconButton(onClick = { viewModel.deleteTask(task.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete task")
                                    }
                                }
                                if (task.notes.isNotBlank()) {
                                    Text(task.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item { StatusPill(task.priority, statusColorFor(task.priority)) }
                                    items(listOf("TODO", "IN_PROGRESS", "COMPLETED", "ON_HOLD")) { st ->
                                        FilterChip(
                                            selected = task.status == st,
                                            onClick = { viewModel.updateTaskStatus(task, st) },
                                            label = { Text(st.replace("_", " ")) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (projects.isEmpty()) {
                        item {
                            EmptyWorkspaceCard(
                                icon = Icons.Filled.Folder,
                                title = "No Active Projects",
                                description = "Organize deliverables, deadlines, meeting notes, and follow-up drafts in local Room storage.",
                                actionLabel = "Create Project",
                                onAction = { showProjectDialog = true }
                            )
                        }
                    } else {
                        items(projects, key = { it.id }) { project ->
                            val linked = tasks.filter { it.projectId == project.id }
                            val completed = linked.count { it.status == "COMPLETED" }
                            val progress = if (linked.isEmpty()) 0f else completed.toFloat() / linked.size
                            BentoCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(project.name, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(project.status, statusColorFor(project.status))
                                    }
                                    IconButton(onClick = { viewModel.deleteProject(project.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete project")
                                    }
                                }
                                if (project.description.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(project.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("Progress: $completed/${linked.size} tasks completed", style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                if (project.meetingNotes.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Notes: ${project.meetingNotes}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (project.followUpDraft.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Follow-up Draft: ${project.followUpDraft}", style = MaterialTheme.typography.labelSmall, color = WarmAmber)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProjectDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var followUp by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showProjectDialog = false },
            title = { Text("New Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Meeting notes") })
                    OutlinedTextField(value = followUp, onValueChange = { followUp = it }, label = { Text("Follow-up message draft") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveProject(null, name, desc, null, "ACTIVE", notes, followUp)
                    showProjectDialog = false
                }) { Text("Save Project") }
            },
            dismissButton = { TextButton(onClick = { showProjectDialog = false }) { Text("Cancel") } }
        )
    }

    if (showTaskDialog) {
        var title by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var priority by remember { mutableStateOf("HIGH") }
        var selectedProjectId by remember { mutableStateOf(projects.firstOrNull()?.id) }

        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            title = { Text("New Task") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task title") }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / follow-up details") })
                    Text("Priority", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")) { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p) })
                        }
                    }
                    if (projects.isNotEmpty()) {
                        Text("Link to Project", style = MaterialTheme.typography.labelSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(projects) { p ->
                                FilterChip(
                                    selected = selectedProjectId == p.id,
                                    onClick = { selectedProjectId = p.id },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveTask(null, selectedProjectId, title, notes, "TODO", priority, null)
                    showTaskDialog = false
                }) { Text("Save Task") }
            },
            dismissButton = { TextButton(onClick = { showTaskDialog = false }) { Text("Cancel") } }
        )
    }
}
