package com.example.jarvis.data

import android.content.Context
import com.example.jarvis.core.ai.AiProviderRouter
import com.example.jarvis.core.database.JarvisDatabase
import com.example.jarvis.core.network.GoogleWorkspaceNetworkClient
import com.example.jarvis.core.network.NetworkMonitor
import com.example.jarvis.core.preferences.JarvisPreferences
import com.example.jarvis.core.security.SecureVault
import com.example.jarvis.orchestrator.JarvisOrchestrator
import com.example.jarvis.voice.VoiceEngine

/**
 * Clean constructor-injection container keeping UI, business logic, database,
 * AI providers, and security policies cleanly separated.
 */
class JarvisContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: JarvisDatabase = JarvisDatabase.getInstance(appContext)
    val preferences: JarvisPreferences = JarvisPreferences(appContext)
    val vault: SecureVault = SecureVault(appContext)
    val networkMonitor: NetworkMonitor = NetworkMonitor(appContext)
    val workspaceClient: GoogleWorkspaceNetworkClient = GoogleWorkspaceNetworkClient()
    val aiRouter: AiProviderRouter = AiProviderRouter(networkMonitor, vault)

    val repository: JarvisRepository = JarvisRepository(
        context = appContext,
        db = database,
        preferences = preferences,
        vault = vault,
        workspaceClient = workspaceClient
    )

    val orchestrator: JarvisOrchestrator = JarvisOrchestrator(
        db = database,
        preferences = preferences,
        aiRouter = aiRouter
    )

    val voiceEngine: VoiceEngine = VoiceEngine(appContext)
}
