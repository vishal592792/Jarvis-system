package com.example.jarvis.core.preferences

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.jarvis.core.database.JarvisDatabase
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager task enforcing user-configured local data retention policy
 * and automatically expiring stale pending approvals.
 */
class RetentionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = JarvisDatabase.getInstance(applicationContext)
        val prefs = JarvisPreferences(applicationContext).current()
        val now = System.currentTimeMillis()
        val cutoffMs = now - TimeUnit.DAYS.toMillis(prefs.retentionDays.toLong())

        db.orchestrationDao().pruneCommandsBefore(cutoffMs)
        db.securityDao().pruneAuditBefore(cutoffMs)

        // Automatically expire overdue approvals
        db.securityDao().getPendingApprovals().forEach { approval ->
            if (now > approval.expiresAtMs) {
                db.securityDao().upsertApproval(
                    approval.copy(status = "EXPIRED", resolvedAtMs = now)
                )
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "jarvis_retention_and_expiry_worker"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RetentionWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
