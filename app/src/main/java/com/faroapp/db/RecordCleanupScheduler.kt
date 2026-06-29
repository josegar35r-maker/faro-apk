package com.faroapp.db

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

/**
 * Periodically deletes person records older than 72 hours.
 *
 * Retention window: 72 hours (critical rescue phase).
 * Schedule: Daily at 2 AM.
 * Runs with network constraint: CONNECTED (optional, for efficiency).
 *
 * Used by CleanupWorker background task.
 */
class RecordCleanupScheduler(private val context: Context) {
    fun scheduleCleanup(personDao: PersonDao) {
        val cleanupWork = PeriodicWorkRequestBuilder<CleanupWorker>(
            1,  // repeat interval: 1 day
            TimeUnit.DAYS
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)  // only clean when battery is good
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .setInitialDelay(2, TimeUnit.HOURS)  // start at 2 AM
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "faro_record_cleanup",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            cleanupWork
        )
    }
}

/**
 * Worker that deletes records older than 72 hours.
 * Runs as a background task scheduled by RecordCleanupScheduler.
 */
class CleanupWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {
    override fun doWork(): Result {
        return try {
            val db = FaroDatabase.getInstance(applicationContext)
            val personDao = db.personDao()

            // Delete records older than 72 hours
            val cutoffTime = System.currentTimeMillis() - (72 * 60 * 60 * 1000)
            runBlocking {
                personDao.deleteOlderThan(cutoffTime)
            }

            Result.success()
        } catch (e: Exception) {
            // Retry on error
            Result.retry()
        }
    }
}
