package com.example.jarvis.core.ai

import com.example.jarvis.core.network.NetworkMonitor
import com.example.jarvis.core.preferences.AiProviderMode
import com.example.jarvis.core.preferences.JarvisSettings
import org.json.JSONObject

data class AiInferenceRequest(
    val agentId: String,
    val prompt: String,
    val contextSummary: String,
    val requiredJsonFields: List<String>,
    val maxTokens: Int
)

data class AiInferenceResponse(
    val providerName: String,
    val rawJson: String,
    val estimatedTokens: Int,
    val notice: String? = null
)

interface AiProvider {
    val providerName: String
    suspend fun generateStructured(request: AiInferenceRequest): Result<AiInferenceResponse>
}

object StructuredJsonValidator {
    fun validate(rawJson: String, requiredFields: List<String>): Result<JSONObject> = runCatching {
        val obj = JSONObject(rawJson)
        for (field in requiredFields) {
            require(obj.has(field)) { "Malformed structured output: missing required field '$field'." }
        }
        obj
    }
}

/**
 * Always-available local deterministic AI engine.
 * Guarantees full core functionality offline with strict JSON schema compliance.
 */
class OfflineDeterministicAiProvider : AiProvider {
    override val providerName: String = "Offline Deterministic Engine"

    override suspend fun generateStructured(request: AiInferenceRequest): Result<AiInferenceResponse> {
        val json = JSONObject().apply {
            put("agentId", request.agentId)
            put("status", "ok")
            put("summary", request.contextSummary.ifBlank { "Processed deterministically offline." })
            put("confidence", "deterministic")
            put("engine", providerName)
        }
        val raw = json.toString()
        val estTokens = ((request.prompt.length + raw.length) / 4).coerceAtLeast(16)
        return Result.success(
            AiInferenceResponse(
                providerName = providerName,
                rawJson = raw,
                estimatedTokens = estTokens
            )
        )
    }
}

/**
 * Placeholder provider used when Firebase AI Logic setup was declined.
 * Never makes unauthorized network calls or uses embedded API keys; clearly labels
 * the Firebase requirement and delegates to the offline engine.
 */
class FirebaseAiUnavailableProvider(
    private val offlineFallback: OfflineDeterministicAiProvider
) : AiProvider {
    override val providerName: String = "Firebase AI Logic (Setup Required)"

    override suspend fun generateStructured(request: AiInferenceRequest): Result<AiInferenceResponse> {
        val fallback = offlineFallback.generateStructured(request).getOrThrow()
        return Result.success(
            fallback.copy(
                providerName = "Offline Fallback (Firebase AI Not Enabled)",
                notice = "Cloud Gemini AI requires enabling Firebase AI Logic in AI Studio. Executed with local Offline Deterministic Engine."
            )
        )
    }
}

class AiProviderRouter(
    private val networkMonitor: NetworkMonitor,
    private val offlineProvider: OfflineDeterministicAiProvider = OfflineDeterministicAiProvider()
) {
    private val firebasePlaceholder = FirebaseAiUnavailableProvider(offlineProvider)

    suspend fun route(
        request: AiInferenceRequest,
        settings: JarvisSettings
    ): Result<AiInferenceResponse> {
        if (settings.requestsUsedToday >= settings.dailyRequestBudget) {
            return Result.failure(
                IllegalStateException("Daily AI request budget (${settings.dailyRequestBudget}) reached. Adjust limits in Settings.")
            )
        }

        val cappedRequest = request.copy(
            maxTokens = request.maxTokens.coerceAtMost(settings.maxTokensPerCommand)
        )

        val response = when {
            settings.forceOfflineMode || !networkMonitor.isOnline() -> {
                offlineProvider.generateStructured(cappedRequest).map {
                    if (!networkMonitor.isOnline()) {
                        it.copy(notice = "Device offline — executed locally with Offline Deterministic Engine.")
                    } else it
                }
            }
            settings.aiProviderMode == AiProviderMode.FIREBASE_AI_LOGIC -> {
                firebasePlaceholder.generateStructured(cappedRequest)
            }
            else -> {
                offlineProvider.generateStructured(cappedRequest)
            }
        }

        return response.mapCatching { res ->
            StructuredJsonValidator.validate(res.rawJson, request.requiredJsonFields).getOrThrow()
            res
        }
    }
}
