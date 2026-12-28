package com.chicken.mail.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chicken.mail.ChickenApp

/**
 * Periodically (and on exact scheduled one-shot triggers) resurfaces due Snoozed threads
 * back into the Inbox and dispatches due Send Later scheduled emails.
 */
class SnoozeAndScheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChickenApp ?: return Result.failure()
        return try {
            app.mailRepository.processDueSnoozedThreads()
            app.mailRepository.processDueScheduledMessages()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
