package com.example.jarvis.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "emails")
data class EmailEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val sender: String,
    val subject: String,
    val snippet: String,
    val body: String,
    val category: String = "Primary",
    val isImportant: Boolean = false,
    val receivedAtMs: Long,
    val summary: String = "",
    val extractedTasks: String = "",
    val replyDraft: String = "",
    val sourceUrl: String = "",
    val accountEmail: String = ""
)

@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String = "",
    val startTimeMs: Long,
    val endTimeMs: Long,
    val timeZoneId: String = "UTC",
    val isAllDay: Boolean = false,
    val location: String = "",
    val attendees: String = "",
    val source: String = "LOCAL", // LOCAL or GOOGLE_CALENDAR
    val hasConflict: Boolean = false,
    val prepNotes: String = ""
)

@Entity(tableName = "research_reports")
data class ResearchReportEntity(
    @PrimaryKey val id: String,
    val query: String,
    val summary: String,
    val verifiedFindings: String,
    val assumptions: String,
    val conflictingInfo: String,
    val missingInfo: String,
    val sourcesJson: String,
    val injectionNeutralized: Boolean = false,
    val createdAtMs: Long
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val deadlineMs: Long?,
    val status: String = "ACTIVE", // ACTIVE, ON_HOLD, COMPLETED
    val meetingNotes: String = "",
    val followUpDraft: String = "",
    val createdAtMs: Long
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val title: String,
    val notes: String = "",
    val status: String = "TODO", // TODO, IN_PROGRESS, COMPLETED, ON_HOLD
    val priority: String = "MEDIUM", // LOW, MEDIUM, HIGH, CRITICAL
    val deadlineMs: Long?,
    val followUpReminderMs: Long? = null,
    val createdAtMs: Long
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    val dateMs: Long,
    val description: String,
    val amountMinorUnits: Long, // Deterministic integer cents (always positive)
    val currency: String = "USD",
    val type: String = "EXPENSE", // INCOME or EXPENSE
    val category: String = "Uncategorized",
    val importBatchId: String? = null,
    val dedupHash: String,
    val isDuplicateFlag: Boolean = false,
    val hasMissingFieldsFlag: Boolean = false
)

@Entity(tableName = "content_items")
data class ContentItemEntity(
    @PrimaryKey val id: String,
    val platform: String = "YouTube", // YouTube, Instagram, Facebook, Custom
    val title: String,
    val idea: String = "",
    val hook: String = "",
    val script: String = "",
    val caption: String = "",
    val description: String = "",
    val hashtags: String = "",
    val status: String = "IDEA", // IDEA, DRAFTING, SCHEDULED, PUBLISHED
    val scheduledDateMs: Long?,
    val updatedAtMs: Long
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val fact: String,
    val category: String = "Preference",
    val source: String = "User Approved",
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val revisionHistory: String = ""
)

@Entity(tableName = "command_runs")
data class CommandRunEntity(
    @PrimaryKey val id: String,
    val rawCommand: String,
    val source: String = "TEXT", // TEXT, VOICE, AUDIO_UPLOAD
    val providerUsed: String,
    val status: String, // RUNNING, COMPLETED, PARTIAL, FAILED, CANCELLED, WAITING_APPROVAL
    val combinedResponse: String = "",
    val tokensUsed: Int = 0,
    val startedAtMs: Long,
    val completedAtMs: Long? = null
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val commandId: String,
    val agentId: String,
    val inputJson: String,
    val expectedOutputSchema: String,
    val dependenciesCsv: String = "",
    val status: String, // PENDING, RUNNING, COMPLETED, FAILED, CANCELLED, WAITING_FOR_APPROVAL
    val outputJson: String = "",
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val startedAtMs: Long? = null,
    val completedAtMs: Long? = null
)

@Entity(tableName = "approval_requests")
data class ApprovalRequestEntity(
    @PrimaryKey val id: String,
    val commandId: String?,
    val agentId: String,
    val actionType: String,
    val accountLabel: String,
    val recipientsOrTarget: String,
    val contentPreview: String,
    val payloadJson: String,
    val payloadHash: String,
    val requestedPermission: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED, CANCELLED, EXPIRED
    val resolvedAtMs: Long? = null
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val timestampMs: Long,
    val agentId: String,
    val eventType: String,
    val severity: String = "INFO", // INFO, WARN, SECURITY_BLOCK, APPROVAL
    val summary: String,
    val details: String = ""
)
