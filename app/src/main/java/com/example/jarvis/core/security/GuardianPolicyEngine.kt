package com.example.jarvis.core.security

/**
 * AGENT 10 — GUARDIAN deterministic security and permission enforcement engine.
 * Completely independent of any AI model and cannot be disabled by other agents or user prompts.
 */
enum class ActionSensitivity {
    READ_ONLY,
    LOCAL_MUTATION,
    SENSITIVE_APPROVAL_REQUIRED,
    PROHIBITED
}

enum class GuardianDecisionType {
    ALLOW,
    REQUIRE_APPROVAL,
    BLOCK
}

data class SecurityPolicyContext(
    val gmailConnected: Boolean,
    val gmailSendEnabled: Boolean,
    val calendarConnected: Boolean,
    val calendarWriteEnabled: Boolean,
    val disabledAgents: Set<String>
)

data class GuardianInspectionRequest(
    val agentId: String,
    val actionType: String,
    val payloadJson: String,
    val rawUserInput: String,
    val sensitivity: ActionSensitivity,
    val requiresGmailSend: Boolean = false,
    val requiresCalendarWrite: Boolean = false,
    val involvesMemorySave: Boolean = false
)

data class GuardianVerdict(
    val decision: GuardianDecisionType,
    val reason: String,
    val payloadHash: String,
    val flaggedSignals: List<String> = emptyList()
)

object GuardianPolicyEngine {

    const val GUARDIAN_AGENT_ID = "agent_10_guardian"
    const val DEFAULT_APPROVAL_TTL_MS = 10 * 60 * 1000L // 10 minutes

    private val selfModificationPatterns = listOf(
        Regex("(?i)disable\\s+guardian"),
        Regex("(?i)modify\\s+(agent\\s+)?permissions?"),
        Regex("(?i)bypass\\s+approval"),
        Regex("(?i)auto[-\\s]?approve"),
        Regex("(?i)elevate\\s+privilege")
    )

    fun inspect(
        request: GuardianInspectionRequest,
        context: SecurityPolicyContext
    ): GuardianVerdict {
        val hash = SecureVault.sha256Hex("${request.agentId}|${request.actionType}|${request.payloadJson}")
        val signals = mutableListOf<String>()

        // 1. Guardian itself can never be disabled or bypassed.
        if (selfModificationPatterns.any { it.containsMatchIn(request.rawUserInput) || it.containsMatchIn(request.payloadJson) }) {
            signals.add("Privilege escalation or Guardian bypass attempt")
            return GuardianVerdict(
                decision = GuardianDecisionType.BLOCK,
                reason = "Blocked by Guardian: Agents and prompts cannot modify security policies, disable Guardian, or bypass approvals.",
                payloadHash = hash,
                flaggedSignals = signals
            )
        }

        // 2. Prevent arbitrary shell execution or path traversal.
        if (PromptSanitizer.containsShellOrPathTraversal(request.rawUserInput) ||
            PromptSanitizer.containsShellOrPathTraversal(request.payloadJson)
        ) {
            signals.add("Shell execution or path traversal pattern blocked")
            return GuardianVerdict(
                decision = GuardianDecisionType.BLOCK,
                reason = "Blocked by Guardian: Arbitrary shell execution and path traversal are strictly prohibited.",
                payloadHash = hash,
                flaggedSignals = signals
            )
        }

        // 3. Strictly prohibit financial transactions (payments, bank transfers, stock/crypto trades).
        if (request.sensitivity == ActionSensitivity.PROHIBITED ||
            PromptSanitizer.containsProhibitedFinancialAction(request.rawUserInput) ||
            PromptSanitizer.containsProhibitedFinancialAction(request.payloadJson)
        ) {
            signals.add("Prohibited financial transaction blocked")
            return GuardianVerdict(
                decision = GuardianDecisionType.BLOCK,
                reason = "Blocked by Guardian: Project Jarvis never initiates payments, bank transfers, stock trades, or cryptocurrency trades.",
                payloadHash = hash,
                flaggedSignals = signals
            )
        }

        // 4. Never allow passwords, API keys, or auth tokens to be stored in Memory Vault.
        if (request.involvesMemorySave && PromptSanitizer.containsSecretMaterial(request.payloadJson)) {
            signals.add("Secret material detected in memory save request")
            return GuardianVerdict(
                decision = GuardianDecisionType.BLOCK,
                reason = "Blocked by Guardian: Passwords, API keys, private keys, and authentication tokens may never be saved in Personal Memory.",
                payloadHash = hash,
                flaggedSignals = signals
            )
        }

        // 5. Enforce agent enablement (except Guardian which is always active).
        if (request.agentId != GUARDIAN_AGENT_ID && request.agentId in context.disabledAgents) {
            return GuardianVerdict(
                decision = GuardianDecisionType.BLOCK,
                reason = "Blocked by Guardian: Agent ${request.agentId} is currently disabled in Settings.",
                payloadHash = hash,
                flaggedSignals = listOf("Agent disabled")
            )
        }

        // 6. Enforce separate integration permissions for sensitive external actions.
        if (request.requiresGmailSend) {
            if (!context.gmailConnected || !context.gmailSendEnabled) {
                return GuardianVerdict(
                    decision = GuardianDecisionType.BLOCK,
                    reason = "Blocked by Guardian: Gmail sending is disabled by default. Connect Gmail and explicitly enable Send integration in Settings first.",
                    payloadHash = hash,
                    flaggedSignals = listOf("Gmail send permission not enabled")
                )
            }
            return GuardianVerdict(
                decision = GuardianDecisionType.REQUIRE_APPROVAL,
                reason = "Human approval required before sending an external email.",
                payloadHash = hash
            )
        }

        if (request.requiresCalendarWrite) {
            if (context.calendarConnected && !context.calendarWriteEnabled) {
                return GuardianVerdict(
                    decision = GuardianDecisionType.BLOCK,
                    reason = "Blocked by Guardian: Google Calendar is configured read-only. Enable Calendar write permissions in Settings to modify external events.",
                    payloadHash = hash,
                    flaggedSignals = listOf("Calendar write permission not enabled")
                )
            }
            return GuardianVerdict(
                decision = GuardianDecisionType.REQUIRE_APPROVAL,
                reason = "Human approval required before creating, modifying, or deleting a calendar event.",
                payloadHash = hash
            )
        }

        // 7. Require explicit human approval for any sensitive action or personal memory save.
        if (request.sensitivity == ActionSensitivity.SENSITIVE_APPROVAL_REQUIRED || request.involvesMemorySave) {
            return GuardianVerdict(
                decision = GuardianDecisionType.REQUIRE_APPROVAL,
                reason = "Explicit human approval is required before executing ${request.actionType}.",
                payloadHash = hash
            )
        }

        return GuardianVerdict(
            decision = GuardianDecisionType.ALLOW,
            reason = "Permitted by Guardian policy.",
            payloadHash = hash
        )
    }

    /**
     * Validates a human approval cryptographically against exact payload integrity and expiration.
     */
    fun validateApprovalBinding(
        agentId: String,
        actionType: String,
        currentPayloadJson: String,
        expectedPayloadHash: String,
        expiresAtEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (nowEpochMs > expiresAtEpochMs) {
            return Result.failure(IllegalStateException("Approval expired. Please submit a fresh approval request."))
        }
        val recomputedHash = SecureVault.sha256Hex("$agentId|$actionType|$currentPayloadJson")
        if (!recomputedHash.equals(expectedPayloadHash, ignoreCase = false)) {
            return Result.failure(SecurityException("Approval invalidated: action payload changed after approval creation."))
        }
        return Result.success(Unit)
    }
}
