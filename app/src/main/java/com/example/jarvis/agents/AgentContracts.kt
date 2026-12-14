package com.example.jarvis.agents

import com.example.jarvis.core.database.ApprovalRequestEntity
import com.example.jarvis.core.database.CalendarEventEntity
import com.example.jarvis.core.database.ContentItemEntity
import com.example.jarvis.core.database.EmailEntity
import com.example.jarvis.core.database.MemoryEntity
import com.example.jarvis.core.database.ProjectEntity
import com.example.jarvis.core.database.ResearchReportEntity
import com.example.jarvis.core.database.TaskEntity
import com.example.jarvis.core.database.TransactionEntity
import com.example.jarvis.core.preferences.JarvisSettings
import com.example.jarvis.core.security.ActionSensitivity

data class AgentMetadata(
    val id: String,
    val codeNumber: String,
    val name: String,
    val roleTitle: String,
    val shortDescription: String,
    val inputSchema: String,
    val outputSchema: String,
    val allowedCapabilities: List<String>,
    val permissionRestrictions: List<String>,
    val taskAcceptanceCriteria: List<String>,
    val isMandatorySecurityAgent: Boolean = false
)

data class AgentExecutionContext(
    val commandId: String,
    val rawCommand: String,
    val settings: JarvisSettings,
    val emails: List<EmailEntity>,
    val events: List<CalendarEventEntity>,
    val projects: List<ProjectEntity>,
    val tasks: List<TaskEntity>,
    val transactions: List<TransactionEntity>,
    val contentItems: List<ContentItemEntity>,
    val memories: List<MemoryEntity>,
    val researchReports: List<ResearchReportEntity>,
    val pendingApprovals: List<ApprovalRequestEntity>
)

data class PendingApprovalDraft(
    val agentId: String,
    val actionType: String,
    val accountLabel: String,
    val recipientsOrTarget: String,
    val contentPreview: String,
    val payloadJson: String,
    val requestedPermission: String
)

data class AgentExecutionResult(
    val agentId: String,
    val status: String, // COMPLETED, WAITING_FOR_APPROVAL, FAILED
    val outputJson: String,
    val humanReadableSummary: String,
    val approvalDraft: PendingApprovalDraft? = null,
    val errorMessage: String? = null
)

interface JarvisAgent {
    val metadata: AgentMetadata
    val defaultSensitivity: ActionSensitivity
    fun canAccept(command: String): Boolean
    suspend fun execute(context: AgentExecutionContext): AgentExecutionResult
}

object AgentIds {
    const val EMAIL = "agent_01_email"
    const val CALENDAR = "agent_02_calendar"
    const val RESEARCH = "agent_03_research"
    const val BUSINESS = "agent_04_business"
    const val FINANCE = "agent_05_finance"
    const val CONTENT = "agent_06_content"
    const val BRIEFING = "agent_07_briefing"
    const val MEMORY = "agent_08_memory"
    const val VOICE = "agent_09_voice"
    const val GUARDIAN = "agent_10_guardian"
}
