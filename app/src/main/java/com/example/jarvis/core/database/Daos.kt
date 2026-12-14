package com.example.jarvis.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EmailDao {
    @Query("SELECT * FROM emails ORDER BY receivedAtMs DESC")
    fun observeAll(): Flow<List<EmailEntity>>

    @Query("SELECT * FROM emails ORDER BY receivedAtMs DESC")
    suspend fun getAll(): List<EmailEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EmailEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: EmailEntity)

    @Query("DELETE FROM emails")
    suspend fun clearAll()
}

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_events ORDER BY startTimeMs ASC")
    fun observeAll(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events ORDER BY startTimeMs ASC")
    suspend fun getAll(): List<CalendarEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CalendarEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CalendarEventEntity)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM calendar_events WHERE source = :source")
    suspend fun deleteBySource(source: String)

    @Query("DELETE FROM calendar_events")
    suspend fun clearAll()
}

@Dao
interface ResearchDao {
    @Query("SELECT * FROM research_reports ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ResearchReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: ResearchReportEntity)

    @Query("DELETE FROM research_reports WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM research_reports")
    suspend fun clearAll()
}

@Dao
interface ProjectTaskDao {
    @Query("SELECT * FROM projects ORDER BY createdAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY createdAtMs DESC")
    suspend fun getProjects(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: String)

    @Query("SELECT * FROM tasks ORDER BY createdAtMs DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY createdAtMs DESC")
    suspend fun getTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: String)

    @Query("DELETE FROM tasks WHERE projectId = :projectId")
    suspend fun deleteTasksByProject(projectId: String)

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM projects")
    suspend fun clearProjects()
}

@Dao
interface FinanceDao {
    @Query("SELECT * FROM transactions ORDER BY dateMs DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateMs DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions WHERE importBatchId IS NOT NULL")
    suspend fun deleteImportedCsvRecords()

    @Query("DELETE FROM transactions")
    suspend fun clearAll()
}

@Dao
interface ContentDao {
    @Query("SELECT * FROM content_items ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_items ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<ContentItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ContentItemEntity)

    @Query("DELETE FROM content_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM content_items")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memory: MemoryEntity)

    @Update
    suspend fun update(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memories")
    suspend fun clearAll()
}

@Dao
interface OrchestrationDao {
    @Query("SELECT * FROM command_runs ORDER BY startedAtMs DESC")
    fun observeCommands(): Flow<List<CommandRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCommand(command: CommandRunEntity)

    @Query("DELETE FROM command_runs WHERE startedAtMs < :cutoffMs")
    suspend fun pruneCommandsBefore(cutoffMs: Long)

    @Query("DELETE FROM command_runs")
    suspend fun clearCommands()

    @Query("SELECT * FROM agent_tasks ORDER BY startedAtMs DESC")
    fun observeTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE commandId = :commandId")
    suspend fun getTasksForCommand(commandId: String): List<AgentTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgentTask(task: AgentTaskEntity)

    @Query("DELETE FROM agent_tasks")
    suspend fun clearAgentTasks()
}

@Dao
interface SecurityDao {
    @Query("SELECT * FROM approval_requests ORDER BY createdAtMs DESC")
    fun observeApprovals(): Flow<List<ApprovalRequestEntity>>

    @Query("SELECT * FROM approval_requests WHERE id = :id LIMIT 1")
    suspend fun getApprovalById(id: String): ApprovalRequestEntity?

    @Query("SELECT * FROM approval_requests WHERE status = 'PENDING'")
    suspend fun getPendingApprovals(): List<ApprovalRequestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApproval(approval: ApprovalRequestEntity)

    @Query("DELETE FROM approval_requests")
    suspend fun clearApprovals()

    @Query("SELECT * FROM audit_logs ORDER BY timestampMs DESC")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAudit(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs WHERE timestampMs < :cutoffMs")
    suspend fun pruneAuditBefore(cutoffMs: Long)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()
}
