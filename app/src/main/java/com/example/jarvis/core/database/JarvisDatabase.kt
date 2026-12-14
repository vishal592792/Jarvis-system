package com.example.jarvis.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EmailEntity::class,
        CalendarEventEntity::class,
        ResearchReportEntity::class,
        ProjectEntity::class,
        TaskEntity::class,
        TransactionEntity::class,
        ContentItemEntity::class,
        MemoryEntity::class,
        CommandRunEntity::class,
        AgentTaskEntity::class,
        ApprovalRequestEntity::class,
        AuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun emailDao(): EmailDao
    abstract fun calendarDao(): CalendarDao
    abstract fun researchDao(): ResearchDao
    abstract fun projectTaskDao(): ProjectTaskDao
    abstract fun financeDao(): FinanceDao
    abstract fun contentDao(): ContentDao
    abstract fun memoryDao(): MemoryDao
    abstract fun orchestrationDao(): OrchestrationDao
    abstract fun securityDao(): SecurityDao

    companion object {
        private const val DB_NAME = "jarvis_local_os.db"

        @Volatile
        private var instance: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
    }
}
