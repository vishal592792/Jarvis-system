package com.example.jarvis.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.jarvis.agents.AgentIds
import com.example.jarvis.ui.components.PinnedCommandBar
import com.example.jarvis.ui.screens.ActivityAndGuardianScreen
import com.example.jarvis.ui.screens.AgentsDirectoryScreen
import com.example.jarvis.ui.screens.CalendarScreen
import com.example.jarvis.ui.screens.CommandCenterScreen
import com.example.jarvis.ui.screens.ContentStudioScreen
import com.example.jarvis.ui.screens.FinanceScreen
import com.example.jarvis.ui.screens.HomeDashboardScreen
import com.example.jarvis.ui.screens.InboxScreen
import com.example.jarvis.ui.screens.MemoryVaultScreen
import com.example.jarvis.ui.screens.MorningBriefingScreen
import com.example.jarvis.ui.screens.ProjectsScreen
import com.example.jarvis.ui.screens.ResearchScreen
import com.example.jarvis.ui.screens.SettingsScreen
import com.example.jarvis.ui.screens.VoiceCenterScreen
import com.example.jarvis.ui.viewmodel.JarvisViewModel
import com.example.ui.theme.JarvisTheme

object JarvisRoutes {
    const val HOME = "home"
    const val AGENTS = "agents"
    const val ACTIVITY = "activity"
    const val AUDIT = "audit"
    const val MEMORY = "memory"
    const val SETTINGS = "settings"
    const val COMMAND = "command_center"
    const val INBOX = "agent_inbox"
    const val CALENDAR = "agent_calendar"
    const val RESEARCH = "agent_research"
    const val PROJECTS = "agent_projects"
    const val FINANCE = "agent_finance"
    const val CONTENT = "agent_content"
    const val BRIEFING = "agent_briefing"
    const val VOICE = "agent_voice"
}

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomNavItems = listOf(
    TopLevelNavItem(JarvisRoutes.HOME, "Home", Icons.Filled.Home),
    TopLevelNavItem(JarvisRoutes.AGENTS, "Agents", Icons.Filled.GridView),
    TopLevelNavItem(JarvisRoutes.ACTIVITY, "Activity", Icons.Filled.Shield),
    TopLevelNavItem(JarvisRoutes.MEMORY, "Memory", Icons.Filled.Memory),
    TopLevelNavItem(JarvisRoutes.SETTINGS, "Settings", Icons.Filled.Settings)
)

@Composable
fun JarvisApp(viewModel: JarvisViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val pendingCount = approvals.count { it.status == "PENDING" }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    fun openAgentRoute(agentId: String) {
        val target = when (agentId) {
            AgentIds.EMAIL -> JarvisRoutes.INBOX
            AgentIds.CALENDAR -> JarvisRoutes.CALENDAR
            AgentIds.RESEARCH -> JarvisRoutes.RESEARCH
            AgentIds.BUSINESS -> JarvisRoutes.PROJECTS
            AgentIds.FINANCE -> JarvisRoutes.FINANCE
            AgentIds.CONTENT -> JarvisRoutes.CONTENT
            AgentIds.BRIEFING -> JarvisRoutes.BRIEFING
            AgentIds.MEMORY -> JarvisRoutes.MEMORY
            AgentIds.VOICE -> JarvisRoutes.VOICE
            AgentIds.GUARDIAN -> JarvisRoutes.ACTIVITY
            else -> JarvisRoutes.AGENTS
        }
        navController.navigate(target) { launchSingleTop = true }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showBottomChrome = currentRoute in bottomNavItems.map { it.route }

    JarvisTheme(darkTheme = settings.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail && showBottomChrome) {
                        Column {
                            if (currentRoute == JarvisRoutes.HOME) {
                                PinnedCommandBar(
                                    onOpenCommandCenter = { navController.navigate(JarvisRoutes.COMMAND) },
                                    onOpenVoice = { navController.navigate(JarvisRoutes.VOICE) }
                                )
                            }
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                bottomNavItems.forEach { item ->
                                    val selected = backStackEntry?.destination?.hierarchy?.any { it.route == item.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(item.route) },
                                        icon = {
                                            if (item.route == JarvisRoutes.ACTIVITY && pendingCount > 0) {
                                                BadgedBox(badge = { Badge { Text("$pendingCount") } }) {
                                                    Icon(item.icon, contentDescription = item.label)
                                                }
                                            } else {
                                                Icon(item.icon, contentDescription = item.label)
                                            }
                                        },
                                        label = { Text(item.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${item.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail && showBottomChrome) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            bottomNavItems.forEach { item ->
                                val selected = backStackEntry?.destination?.hierarchy?.any { it.route == item.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = JarvisRoutes.HOME,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(JarvisRoutes.HOME) {
                            HomeDashboardScreen(
                                viewModel = viewModel,
                                onOpenCommandCenter = { navController.navigate(JarvisRoutes.COMMAND) },
                                onOpenAgent = ::openAgentRoute,
                                onOpenApprovals = { navigateTopLevel(JarvisRoutes.ACTIVITY) },
                                onOpenAuditLog = { navController.navigate(JarvisRoutes.AUDIT) },
                                onOpenSettings = { navigateTopLevel(JarvisRoutes.SETTINGS) }
                            )
                        }
                        composable(JarvisRoutes.AGENTS) {
                            AgentsDirectoryScreen(
                                viewModel = viewModel,
                                onOpenAgent = ::openAgentRoute
                            )
                        }
                        composable(JarvisRoutes.ACTIVITY) {
                            ActivityAndGuardianScreen(viewModel = viewModel, initialTab = "Approvals")
                        }
                        composable(JarvisRoutes.AUDIT) {
                            ActivityAndGuardianScreen(
                                viewModel = viewModel,
                                initialTab = "Audit Log",
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(JarvisRoutes.MEMORY) {
                            MemoryVaultScreen(viewModel = viewModel)
                        }
                        composable(JarvisRoutes.SETTINGS) {
                            SettingsScreen(viewModel = viewModel)
                        }
                        composable(JarvisRoutes.COMMAND) {
                            CommandCenterScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenVoice = { navController.navigate(JarvisRoutes.VOICE) },
                                onOpenApprovals = { navigateTopLevel(JarvisRoutes.ACTIVITY) }
                            )
                        }
                        composable(JarvisRoutes.INBOX) {
                            InboxScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(JarvisRoutes.CALENDAR) {
                            CalendarScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(JarvisRoutes.RESEARCH) {
                            ResearchScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(JarvisRoutes.PROJECTS) {
                            ProjectsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(JarvisRoutes.FINANCE) {
                            FinanceScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(JarvisRoutes.CONTENT) {
                            ContentStudioScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable(JarvisRoutes.BRIEFING) {
                            MorningBriefingScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navigateTopLevel(JarvisRoutes.SETTINGS) }
                            )
                        }
                        composable(JarvisRoutes.VOICE) {
                            VoiceCenterScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenCommandCenter = { navController.navigate(JarvisRoutes.COMMAND) }
                            )
                        }
                    }
                }
            }
        }
    }
}
