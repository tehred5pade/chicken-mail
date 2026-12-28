package com.chicken.mail.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chicken.mail.ChickenApp

class EmailSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChickenApp ?: return Result.failure()
        return try {
            app.mailRepository.syncAllAccounts(notifyNewMail = true)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
