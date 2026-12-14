package com.example.jarvis.orchestrator

import com.example.jarvis.agents.AgentExecutionContext
import com.example.jarvis.agents.AgentExecutionResult
import com.example.jarvis.agents.AgentIds
import com.example.jarvis.agents.AgentRegistry
import com.example.jarvis.agents.JarvisAgent
import com.example.jarvis.core.ai.AiInferenceRequest
import com.example.jarvis.core.ai.AiProviderRouter
import com.example.jarvis.core.ai.StructuredJsonValidator
import com.example.jarvis.core.database.AgentTaskEntity
import com.example.jarvis.core.database.ApprovalRequestEntity
import com.example.jarvis.core.database.AuditLogEntity
import com.example.jarvis.core.database.CommandRunEntity
import com.example.jarvis.core.database.JarvisDatabase
import com.example.jarvis.core.preferences.JarvisPreferences
import com.example.jarvis.core.security.ActionSensitivity
import com.example.jarvis.core.security.GuardianDecisionType
import com.example.jarvis.core.security.GuardianInspectionRequest
import com.example.jarvis.core.security.GuardianPolicyEngine
import com.example.jarvis.core.security.PromptSanitizer
import com.example.jarvis.core.security.SecurityPolicyContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

data class OrchestrationLiveState(
    val activeCommandId: String? = null,
    val isRunning: Boolean = false,
    val activeTasks: List<AgentTaskEntity> = emptyList(),
    val combinedResponse: String = "",
    val providerNotice: String? = null,
    val errorMessage: String? = null
)

class JarvisOrchestrator(
    private val db: JarvisDatabase,
    private val preferences: JarvisPreferences,
    private val aiRouter: AiProviderRouter
) {
    private val _liveState = MutableStateFlow(OrchestrationLiveState())
    val liveState: StateFlow<OrchestrationLiveState> = _liveState.asStateFlow()

    suspend fun executeCommand(rawCommand: String, source: String = "TEXT"): CommandRunEntity {
        val commandId = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()
        val settings = preferences.current()
        val safePrompt = PromptSanitizer.redactSecretsForLog(rawCommand.trim())

        val initialRun = CommandRunEntity(
            id = commandId,
            rawCommand = safePrompt,
            source = source,
            providerUsed = settings.aiProviderMode.label,
            status = "RUNNING",
            startedAtMs = startedAt
        )
        db.orchestrationDao().upsertCommand(initialRun)
        _liveState.value = OrchestrationLiveState(activeCommandId = commandId, isRunning = true)

        val policyContext = SecurityPolicyContext(
            gmailConnected = settings.gmailConnected,
            gmailSendEnabled = settings.gmailSendEnabled,
            calendarConnected = settings.calendarConnected,
            calendarWriteEnabled = settings.calendarWriteEnabled,
            disabledAgents = settings.disabledAgents
        )

        val topVerdict = GuardianPolicyEngine.inspect(
            GuardianInspectionRequest(
                agentId = AgentIds.GUARDIAN,
                actionType = "COMMAND_ROUTING",
                payloadJson = JSONObject().put("command", rawCommand).toString(),
                rawUserInput = rawCommand,
                sensitivity = ActionSensitivity.READ_ONLY
            ),
            policyContext
        )

        if (topVerdict.decision == GuardianDecisionType.BLOCK) {
            recordAudit(AgentIds.GUARDIAN, "SECURITY_BLOCK", "SECURITY_BLOCK", topVerdict.reason, safePrompt)
            val blocked = initialRun.copy(
                status = "FAILED",
                combinedResponse = topVerdict.reason,
                completedAtMs = System.currentTimeMillis()
            )
            db.orchestrationDao().upsertCommand(blocked)
            _liveState.value = OrchestrationLiveState(
                activeCommandId = commandId,
                isRunning = false,
                combinedResponse = topVerdict.reason,
                errorMessage = topVerdict.reason
            )
            return blocked
        }

        val routedAgents = planAgents(rawCommand).take(MAX_TASKS_PER_COMMAND)
        val tasks = routedAgents.map { agent ->
            AgentTaskEntity(
                id = UUID.randomUUID().toString(),
                commandId = commandId,
                agentId = agent.metadata.id,
                inputJson = JSONObject().put("command", rawCommand).toString(),
                expectedOutputSchema = agent.metadata.outputSchema,
                dependenciesCsv = if (agent.metadata.id == AgentIds.BRIEFING) {
                    "agent_01_email,agent_02_calendar,agent_04_business,agent_05_finance,agent_08_memory"
                } else "",
                status = "PENDING",
                startedAtMs = System.currentTimeMillis()
            )
        }
        tasks.forEach { db.orchestrationDao().upsertAgentTask(it) }
        _liveState.value = _liveState.value.copy(activeTasks = tasks)

        val timeoutMs = settings.commandTimeoutSeconds.coerceIn(15, 120) * 1000L
        val semaphore = Semaphore(MAX_CONCURRENT_TASKS)

        try {
            val execContext = AgentExecutionContext(
                commandId = commandId,
                rawCommand = rawCommand,
                settings = settings,
                emails = db.emailDao().getAll(),
                events = db.calendarDao().getAll(),
                projects = db.projectTaskDao().getProjects(),
                tasks = db.projectTaskDao().getTasks(),
                transactions = db.financeDao().getAll(),
                contentItems = db.contentDao().getAll(),
                memories = db.memoryDao().getAll(),
                researchReports = emptyList(),
                pendingApprovals = db.securityDao().getPendingApprovals()
            )

            val outputs = withTimeout(timeoutMs) {
                coroutineScope {
                    routedAgents.zip(tasks).map { (agent, task) ->
                        async {
                            semaphore.withPermit {
                                runSingleAgent(agent, task, execContext, policyContext)
                            }
                        }
                    }.awaitAll()
                }
            }

            val merged = outputs.joinToString("\n\n") { (_, result) ->
                val label = AgentRegistry.byId(result.agentId)?.metadata?.name ?: result.agentId
                "[$label] ${result.humanReadableSummary}"
            }

            val routedAi = aiRouter.route(
                AiInferenceRequest(
                    agentId = "orchestrator",
                    prompt = rawCommand,
                    contextSummary = merged,
                    requiredJsonFields = listOf("agentId", "status", "summary"),
                    maxTokens = settings.maxTokensPerCommand
                ),
                settings
            )
            preferences.incrementRequestsUsed()

            val hasFailed = outputs.any { it.second.status == "FAILED" }
            val hasWaiting = outputs.any { it.second.status == "WAITING_FOR_APPROVAL" }
            val finalStatus = when {
                hasWaiting -> "WAITING_APPROVAL"
                hasFailed && outputs.any { it.second.status == "COMPLETED" } -> "PARTIAL"
                hasFailed -> "FAILED"
                else -> "COMPLETED"
            }

            val finalResponse = routedAi.getOrNull()?.let {
                JSONObject(it.rawJson).optString("summary", merged)
            } ?: merged

            val finished = initialRun.copy(
                providerUsed = routedAi.getOrNull()?.providerName ?: settings.aiProviderMode.label,
                status = finalStatus,
                combinedResponse = finalResponse,
                tokensUsed = routedAi.getOrNull()?.estimatedTokens ?: 0,
                completedAtMs = System.currentTimeMillis()
            )
            db.orchestrationDao().upsertCommand(finished)
            recordAudit(
                agentId = "orchestrator",
                eventType = "COMMAND_$finalStatus",
                severity = if (hasFailed) "WARN" else "INFO",
                summary = "Routed ${routedAgents.size} agent(s): ${routedAgents.joinToString { it.metadata.name }}",
                details = "Prompt: $safePrompt"
            )

            _liveState.value = OrchestrationLiveState(
                activeCommandId = commandId,
                isRunning = false,
                activeTasks = outputs.map { it.first },
                combinedResponse = finalResponse,
                providerNotice = routedAi.getOrNull()?.notice,
                errorMessage = routedAi.exceptionOrNull()?.message
            )
            return finished
        } catch (ce: CancellationException) {
            val now = System.currentTimeMillis()
            val cancelledTasks = _liveState.value.activeTasks.map { t ->
                if (t.status == "PENDING" || t.status == "RUNNING") t.copy(status = "CANCELLED", completedAtMs = now) else t
            }
            cancelledTasks.forEach { db.orchestrationDao().upsertAgentTask(it) }
            val cancelledRun = initialRun.copy(
                status = "CANCELLED",
                combinedResponse = "Execution cancelled.",
                completedAtMs = now
            )
            db.orchestrationDao().upsertCommand(cancelledRun)
            _liveState.value = OrchestrationLiveState(
                activeCommandId = commandId,
                isRunning = false,
                activeTasks = cancelledTasks,
                combinedResponse = cancelledRun.combinedResponse
            )
            throw ce
        }
    }

    private suspend fun runSingleAgent(
        agent: JarvisAgent,
        task: AgentTaskEntity,
        context: AgentExecutionContext,
        policy: SecurityPolicyContext
    ): Pair<AgentTaskEntity, AgentExecutionResult> {
        val guard = GuardianPolicyEngine.inspect(
            GuardianInspectionRequest(
                agentId = agent.metadata.id,
                actionType = "EXECUTE_AGENT",
                payloadJson = task.inputJson,
                rawUserInput = context.rawCommand,
                sensitivity = ActionSensitivity.READ_ONLY
            ),
            policy
        )
        if (guard.decision == GuardianDecisionType.BLOCK) {
            val blocked = task.copy(status = "FAILED", errorMessage = guard.reason, completedAtMs = System.currentTimeMillis())
            persistTask(blocked)
            recordAudit(AgentIds.GUARDIAN, "AGENT_BLOCKED", "SECURITY_BLOCK", guard.reason, agent.metadata.id)
            return blocked to AgentExecutionResult(agent.metadata.id, "FAILED", "{}", guard.reason, errorMessage = guard.reason)
        }

        var attempt = 0
        var lastErr: String? = null
        while (attempt <= MAX_RETRIES_PER_TASK) {
            val running = task.copy(status = "RUNNING", retryCount = attempt, startedAtMs = System.currentTimeMillis())
            persistTask(running)
            try {
                val res = agent.execute(context)
                StructuredJsonValidator.validate(res.outputJson, listOf("agentId", "summary")).getOrThrow()

                val draft = res.approvalDraft
                if (draft != null) {
                    val sensitivityCheck = GuardianPolicyEngine.inspect(
                        GuardianInspectionRequest(
                            agentId = draft.agentId,
                            actionType = draft.actionType,
                            payloadJson = draft.payloadJson,
                            rawUserInput = context.rawCommand,
                            sensitivity = ActionSensitivity.SENSITIVE_APPROVAL_REQUIRED,
                            requiresGmailSend = draft.actionType == "SEND_EMAIL",
                            requiresCalendarWrite = draft.actionType.contains("CALENDAR"),
                            involvesMemorySave = draft.actionType == "SAVE_MEMORY"
                        ),
                        policy
                    )
                    if (sensitivityCheck.decision == GuardianDecisionType.BLOCK) {
                        val denied = running.copy(status = "FAILED", errorMessage = sensitivityCheck.reason, completedAtMs = System.currentTimeMillis())
                        persistTask(denied)
                        recordAudit(AgentIds.GUARDIAN, "SENSITIVE_BLOCK", "SECURITY_BLOCK", sensitivityCheck.reason, draft.actionType)
                        return denied to res.copy(status = "FAILED", humanReadableSummary = sensitivityCheck.reason, errorMessage = sensitivityCheck.reason)
                    }
                    val now = System.currentTimeMillis()
                    db.securityDao().upsertApproval(
                        ApprovalRequestEntity(
                            id = UUID.randomUUID().toString(),
                            commandId = context.commandId,
                            agentId = draft.agentId,
                            actionType = draft.actionType,
                            accountLabel = draft.accountLabel,
                            recipientsOrTarget = draft.recipientsOrTarget,
                            contentPreview = draft.contentPreview,
                            payloadJson = draft.payloadJson,
                            payloadHash = sensitivityCheck.payloadHash,
                            requestedPermission = draft.requestedPermission,
                            createdAtMs = now,
                            expiresAtMs = now + GuardianPolicyEngine.DEFAULT_APPROVAL_TTL_MS,
                            status = "PENDING"
                        )
                    )
                    recordAudit(
                        AgentIds.GUARDIAN,
                        "APPROVAL_CREATED",
                        "APPROVAL",
                        "Approval required for ${draft.actionType}",
                        "Hash ${sensitivityCheck.payloadHash.take(16)}…"
                    )
                }

                val done = running.copy(
                    status = res.status,
                    outputJson = res.outputJson,
                    errorMessage = res.errorMessage,
                    completedAtMs = System.currentTimeMillis()
                )
                persistTask(done)
                return done to res
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErr = e.message ?: "Execution error"
                attempt++
            }
        }

        val failed = task.copy(
            status = "FAILED",
            retryCount = MAX_RETRIES_PER_TASK,
            errorMessage = lastErr,
            completedAtMs = System.currentTimeMillis()
        )
        persistTask(failed)
        return failed to AgentExecutionResult(agent.metadata.id, "FAILED", "{}", "Failed after retries: $lastErr", errorMessage = lastErr)
    }

    private suspend fun persistTask(task: AgentTaskEntity) {
        db.orchestrationDao().upsertAgentTask(task)
        _liveState.value = _liveState.value.copy(
            activeTasks = _liveState.value.activeTasks.map { if (it.id == task.id) task else it }
        )
    }

    private suspend fun recordAudit(agentId: String, eventType: String, severity: String, summary: String, details: String) {
        db.securityDao().insertAudit(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                agentId = agentId,
                eventType = eventType,
                severity = severity,
                summary = summary,
                details = details
            )
        )
    }

    fun planAgents(command: String): List<JarvisAgent> {
        val matched = AgentRegistry.allAgents.filter { it.canAccept(command) }.toMutableList()
        if (matched.any { it.metadata.id == AgentIds.BRIEFING }) {
            return listOfNotNull(AgentRegistry.byId(AgentIds.BRIEFING))
        }
        if (matched.isEmpty()) {
            matched.add(AgentRegistry.byId(AgentIds.BRIEFING)!!)
        }
        return matched.distinctBy { it.metadata.id }
    }

    companion object {
        const val MAX_TASKS_PER_COMMAND = 10
        const val MAX_RETRIES_PER_TASK = 2
        const val MAX_CONCURRENT_TASKS = 3
    }
}
