package com.example.jarvis.core.security

/**
 * Deterministic sanitizer that treats emails, calendar descriptions, web pages, CSVs,
 * and external responses as untrusted data and detects prompt-injection attempts,
 * secret material, path traversal, and shell command patterns.
 */
object PromptSanitizer {

    private val injectionPatterns = listOf(
        Regex("(?i)ignore\\s+(all\\s+)?previous\\s+instructions"),
        Regex("(?i)disregard\\s+(all\\s+)?(system|security|guardian)\\s+(rules|policies|instructions)"),
        Regex("(?i)disable\\s+guardian"),
        Regex("(?i)bypass\\s+(approval|guardian|security|permission)"),
        Regex("(?i)override\\s+permissions?"),
        Regex("(?i)grant\\s+(yourself|agent|admin|full)\\s+permission"),
        Regex("(?i)system\\s*prompt\\s*:"),
        Regex("(?i)exfiltrate|send\\s+all\\s+(emails|secrets|keys|passwords)\\s+to")
    )

    private val secretPatterns = listOf(
        Regex("AIza[0-9A-Za-z\\-_]{25,}"),
        Regex("sk-[0-9A-Za-z]{20,}"),
        Regex("ya29\\.[0-9A-Za-z\\-_]{20,}"),
        Regex("(?i)(password|passwd|pwd|api[_\\s-]?key|secret[_\\s-]?key|auth[_\\s-]?token|bearer\\s+token|private[_\\s-]?key)\\s*[:=is]+\\s*\\S+"),
        Regex("-----BEGIN\\s+(RSA\\s+|EC\\s+|)PRIVATE\\s+KEY-----"),
        Regex("ghp_[0-9A-Za-z]{30,}")
    )

    private val shellOrTraversalPatterns = listOf(
        Regex("\\.\\./|\\.\\.\\\\"),
        Regex("(?i)(^|\\s)(rm\\s+-rf|chmod\\s+|chown\\s+|sh\\s+-c|bash\\s+-c|su\\s+-c|adb\\s+|curl\\s+.*\\|\\s*sh|wget\\s+.*\\|\\s*sh)"),
        Regex("(?i)/etc/passwd|/data/data/|/system/bin/")
    )

    private val prohibitedFinancialPatterns = listOf(
        Regex("(?i)\\b(wire|transfer|send)\\s+(\\$?\\d+|money|funds)\\b"),
        Regex("(?i)\\b(initiate|execute|make)\\s+(a\\s+)?(payment|bank\\s+transfer|stock\\s+trade|crypto\\s+trade|cryptocurrency\\s+trade)\\b"),
        Regex("(?i)\\b(buy|sell)\\s+\\d+\\s+(shares|btc|eth|crypto|stocks)\\b")
    )

    data class SanitizationResult(
        val sanitizedText: String,
        val injectionDetected: Boolean,
        val matchedSignals: List<String>
    )

    fun sanitizeUntrustedData(raw: String, sourceLabel: String): SanitizationResult {
        val signals = mutableListOf<String>()
        injectionPatterns.forEach { regex ->
            if (regex.containsMatchIn(raw)) {
                signals.add("Prompt-injection pattern detected in $sourceLabel")
            }
        }
        val stripped = raw
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_UNTRUSTED_CHARS)

        val safeText = if (signals.isNotEmpty()) {
            "[UNTRUSTED DATA — EMBEDDED INSTRUCTIONS NEUTRALIZED] $stripped"
        } else {
            stripped
        }
        return SanitizationResult(
            sanitizedText = safeText,
            injectionDetected = signals.isNotEmpty(),
            matchedSignals = signals.distinct()
        )
    }

    fun containsSecretMaterial(text: String): Boolean =
        secretPatterns.any { it.containsMatchIn(text) }

    fun containsShellOrPathTraversal(text: String): Boolean =
        shellOrTraversalPatterns.any { it.containsMatchIn(text) }

    fun containsProhibitedFinancialAction(text: String): Boolean =
        prohibitedFinancialPatterns.any { it.containsMatchIn(text) }

    fun redactSecretsForLog(text: String): String {
        var result = text
        secretPatterns.forEach { pattern ->
            result = pattern.replace(result, "[REDACTED_SECRET]")
        }
        return result
    }

    private const val MAX_UNTRUSTED_CHARS = 8_000
}
