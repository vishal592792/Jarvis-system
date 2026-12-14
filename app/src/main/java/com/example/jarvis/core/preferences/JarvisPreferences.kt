package com.example.jarvis.core.preferences

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.TimeZone

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_os_preferences")

enum class AiProviderMode(val label: String) {
    OFFLINE_DETERMINISTIC("Offline Deterministic Engine"),
    CUSTOM_API_PROVIDER("Custom AI API Provider"),
    FIREBASE_AI_LOGIC("Firebase AI Logic (Requires Setup)"),
    LOCAL_ON_DEVICE("On-Device Engine")
}

data class JarvisSettings(
    // General
    val darkTheme: Boolean = true,
    val language: String = "English (US)",
    val timeZoneId: String = TimeZone.getDefault().id,
    val dateFormat: String = "MMM dd, yyyy",
    val use24HourClock: Boolean = false,
    val notificationsEnabled: Boolean = false,

    // AI & Budgets
    val aiProviderMode: AiProviderMode = AiProviderMode.OFFLINE_DETERMINISTIC,
    val selectedModel: String = "jarvis-deterministic-v1",
    val customApiProviderLabel: String = "OpenAI",
    val customApiBaseUrl: String = "https://api.openai.com/v1/chat/completions",
    val customApiModel: String = "gpt-4o-mini",
    val forceOfflineMode: Boolean = false,
    val maxTokensPerCommand: Int = 4096,
    val dailyRequestBudget: Int = 100,
    val requestsUsedToday: Int = 0,
    val monthlySpendLimitUsd: Double = 10.0,
    val commandTimeoutSeconds: Int = 120,

    // Agents
    val disabledAgents: Set<String> = emptySet(),

    // Voice
    val speechProvider: String = "Android SpeechRecognizer",
    val ttsVoiceName: String = "System Default",
    val ttsSpeechRate: Float = 1.0f,
    val autoSpeakResponses: Boolean = false,

    // Integrations (read-only defaults!)
    val gmailConnected: Boolean = false,
    val gmailAccountEmail: String = "",
    val gmailSendEnabled: Boolean = false,
    val calendarConnected: Boolean = false,
    val calendarAccountEmail: String = "",
    val calendarWriteEnabled: Boolean = false,
    val whisperModelInstalled: Boolean = false,

    // Privacy & Retention
    val retentionDays: Int = 30
)

class JarvisPreferences(private val context: Context) {

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            darkTheme = prefs[KEY_DARK_THEME] ?: true,
            language = prefs[KEY_LANGUAGE] ?: "English (US)",
            timeZoneId = prefs[KEY_TIMEZONE] ?: TimeZone.getDefault().id,
            dateFormat = prefs[KEY_DATE_FORMAT] ?: "MMM dd, yyyy",
            use24HourClock = prefs[KEY_24H_CLOCK] ?: false,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: false,
            aiProviderMode = runCatching {
                AiProviderMode.valueOf(prefs[KEY_AI_PROVIDER] ?: AiProviderMode.OFFLINE_DETERMINISTIC.name)
            }.getOrDefault(AiProviderMode.OFFLINE_DETERMINISTIC),
            selectedModel = prefs[KEY_SELECTED_MODEL] ?: "jarvis-deterministic-v1",
            customApiProviderLabel = prefs[KEY_CUSTOM_API_LABEL] ?: "OpenAI",
            customApiBaseUrl = prefs[KEY_CUSTOM_API_URL] ?: "https://api.openai.com/v1/chat/completions",
            customApiModel = prefs[KEY_CUSTOM_API_MODEL] ?: "gpt-4o-mini",
            forceOfflineMode = prefs[KEY_FORCE_OFFLINE] ?: false,
            maxTokensPerCommand = prefs[KEY_MAX_TOKENS] ?: 4096,
            dailyRequestBudget = prefs[KEY_DAILY_REQUEST_BUDGET] ?: 100,
            requestsUsedToday = prefs[KEY_REQUESTS_USED] ?: 0,
            monthlySpendLimitUsd = prefs[KEY_SPEND_LIMIT] ?: 10.0,
            commandTimeoutSeconds = prefs[KEY_TIMEOUT_SEC] ?: 120,
            disabledAgents = prefs[KEY_DISABLED_AGENTS] ?: emptySet(),
            speechProvider = prefs[KEY_SPEECH_PROVIDER] ?: "Android SpeechRecognizer",
            ttsVoiceName = prefs[KEY_TTS_VOICE] ?: "System Default",
            ttsSpeechRate = prefs[KEY_TTS_RATE] ?: 1.0f,
            autoSpeakResponses = prefs[KEY_AUTO_SPEAK] ?: false,
            gmailConnected = prefs[KEY_GMAIL_CONNECTED] ?: false,
            gmailAccountEmail = prefs[KEY_GMAIL_EMAIL] ?: "",
            gmailSendEnabled = prefs[KEY_GMAIL_SEND_ENABLED] ?: false,
            calendarConnected = prefs[KEY_CAL_CONNECTED] ?: false,
            calendarAccountEmail = prefs[KEY_CAL_EMAIL] ?: "",
            calendarWriteEnabled = prefs[KEY_CAL_WRITE_ENABLED] ?: false,
            whisperModelInstalled = prefs[KEY_WHISPER_INSTALLED] ?: false,
            retentionDays = prefs[KEY_RETENTION_DAYS] ?: 30
        )
    }

    suspend fun current(): JarvisSettings = settingsFlow.first()

    suspend fun update(transform: (MutableMap<Preferences.Key<*>, Any>) -> Unit) {
        // Not used directly; type-safe helpers below.
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.jarvisDataStore.edit { it[KEY_DARK_THEME] = enabled }
    }

    suspend fun setUse24HourClock(enabled: Boolean) {
        context.jarvisDataStore.edit { it[KEY_24H_CLOCK] = enabled }
    }

    suspend fun setTimeZone(tz: String) {
        context.jarvisDataStore.edit { it[KEY_TIMEZONE] = tz }
    }

    suspend fun setDateFormat(format: String) {
        context.jarvisDataStore.edit { it[KEY_DATE_FORMAT] = format }
    }

    suspend fun setLanguage(language: String) {
        context.jarvisDataStore.edit { it[KEY_LANGUAGE] = language }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[KEY_NOTIFICATIONS] = enabled }
    }

    suspend fun setAiProvider(mode: AiProviderMode) {
        context.jarvisDataStore.edit { it[KEY_AI_PROVIDER] = mode.name }
    }

    suspend fun setSelectedModel(model: String) {
        context.jarvisDataStore.edit { it[KEY_SELECTED_MODEL] = model }
    }

    suspend fun setCustomApiConfig(providerLabel: String, baseUrl: String, model: String) {
        context.jarvisDataStore.edit {
            it[KEY_CUSTOM_API_LABEL] = providerLabel.trim().ifBlank { "Custom API" }
            it[KEY_CUSTOM_API_URL] = baseUrl.trim()
            it[KEY_CUSTOM_API_MODEL] = model.trim().ifBlank { "gpt-4o-mini" }
            it[KEY_SELECTED_MODEL] = model.trim().ifBlank { "gpt-4o-mini" }
        }
    }

    suspend fun setForceOffline(enabled: Boolean) {
        context.jarvisDataStore.edit { it[KEY_FORCE_OFFLINE] = enabled }
    }

    suspend fun setAiBudgets(maxTokens: Int, dailyRequests: Int, spendLimit: Double, timeoutSec: Int) {
        context.jarvisDataStore.edit {
            it[KEY_MAX_TOKENS] = maxTokens.coerceIn(512, 32768)
            it[KEY_DAILY_REQUEST_BUDGET] = dailyRequests.coerceIn(5, 10000)
            it[KEY_SPEND_LIMIT] = spendLimit.coerceIn(0.0, 500.0)
            it[KEY_TIMEOUT_SEC] = timeoutSec.coerceIn(15, 120)
        }
    }

    suspend fun incrementRequestsUsed() {
        context.jarvisDataStore.edit {
            it[KEY_REQUESTS_USED] = (it[KEY_REQUESTS_USED] ?: 0) + 1
        }
    }

    suspend fun toggleAgentEnabled(agentId: String, enabled: Boolean) {
        // Guardian (agent_10_guardian) can NEVER be disabled.
        if (agentId == "agent_10_guardian") return
        context.jarvisDataStore.edit { prefs ->
            val current = (prefs[KEY_DISABLED_AGENTS] ?: emptySet()).toMutableSet()
            if (enabled) current.remove(agentId) else current.add(agentId)
            prefs[KEY_DISABLED_AGENTS] = current
        }
    }

    suspend fun setVoiceSettings(ttsRate: Float, autoSpeak: Boolean, voiceName: String) {
        context.jarvisDataStore.edit {
            it[KEY_TTS_RATE] = ttsRate.coerceIn(0.5f, 2.0f)
            it[KEY_AUTO_SPEAK] = autoSpeak
            it[KEY_TTS_VOICE] = voiceName
        }
    }

    suspend fun setGmailConnection(connected: Boolean, email: String) {
        context.jarvisDataStore.edit {
            it[KEY_GMAIL_CONNECTED] = connected
            it[KEY_GMAIL_EMAIL] = email
            if (!connected) it[KEY_GMAIL_SEND_ENABLED] = false
        }
    }

    suspend fun setGmailSendEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[KEY_GMAIL_SEND_ENABLED] = enabled }
    }

    suspend fun setCalendarConnection(connected: Boolean, email: String) {
        context.jarvisDataStore.edit {
            it[KEY_CAL_CONNECTED] = connected
            it[KEY_CAL_EMAIL] = email
            if (!connected) it[KEY_CAL_WRITE_ENABLED] = false
        }
    }

    suspend fun setCalendarWriteEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[KEY_CAL_WRITE_ENABLED] = enabled }
    }

    suspend fun setRetentionDays(days: Int) {
        context.jarvisDataStore.edit { it[KEY_RETENTION_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun resetAllPreferences() {
        context.jarvisDataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_TIMEZONE = stringPreferencesKey("timezone")
        private val KEY_DATE_FORMAT = stringPreferencesKey("date_format")
        private val KEY_24H_CLOCK = booleanPreferencesKey("clock_24h")
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
        private val KEY_SELECTED_MODEL = stringPreferencesKey("selected_model")
        private val KEY_CUSTOM_API_LABEL = stringPreferencesKey("custom_api_label")
        private val KEY_CUSTOM_API_URL = stringPreferencesKey("custom_api_url")
        private val KEY_CUSTOM_API_MODEL = stringPreferencesKey("custom_api_model")
        private val KEY_FORCE_OFFLINE = booleanPreferencesKey("force_offline")
        private val KEY_MAX_TOKENS = intPreferencesKey("max_tokens")
        private val KEY_DAILY_REQUEST_BUDGET = intPreferencesKey("daily_request_budget")
        private val KEY_REQUESTS_USED = intPreferencesKey("requests_used")
        private val KEY_SPEND_LIMIT = doublePreferencesKey("spend_limit")
        private val KEY_TIMEOUT_SEC = intPreferencesKey("timeout_sec")
        private val KEY_DISABLED_AGENTS = stringSetPreferencesKey("disabled_agents")
        private val KEY_SPEECH_PROVIDER = stringPreferencesKey("speech_provider")
        private val KEY_TTS_VOICE = stringPreferencesKey("tts_voice")
        private val KEY_TTS_RATE = floatPreferencesKey("tts_rate")
        private val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        private val KEY_GMAIL_CONNECTED = booleanPreferencesKey("gmail_connected")
        private val KEY_GMAIL_EMAIL = stringPreferencesKey("gmail_email")
        private val KEY_GMAIL_SEND_ENABLED = booleanPreferencesKey("gmail_send_enabled")
        private val KEY_CAL_CONNECTED = booleanPreferencesKey("cal_connected")
        private val KEY_CAL_EMAIL = stringPreferencesKey("cal_email")
        private val KEY_CAL_WRITE_ENABLED = booleanPreferencesKey("cal_write_enabled")
        private val KEY_WHISPER_INSTALLED = booleanPreferencesKey("whisper_installed")
        private val KEY_RETENTION_DAYS = intPreferencesKey("retention_days")
    }
}
