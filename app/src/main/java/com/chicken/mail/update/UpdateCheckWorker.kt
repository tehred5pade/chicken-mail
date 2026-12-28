package com.chicken.mail.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chicken.mail.BuildConfig
import com.chicken.mail.ChickenApp

/**
 * Daily background worker that checks GitHub for a newer Chicken release and posts a
 * non-intrusive update notification when a new version is published.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChickenApp ?: return Result.failure()
        val settings = app.settingsRepository.getCurrentSettings()
        if (!settings.autoCheckUpdates) return Result.success()

        val result = app.updateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
        val release = result.getOrNull() ?: return Result.success()

        if (settings.lastNotifiedUpdateTag != release.tagName) {
            app.notificationManager.showUpdateAvailableNotification(release)
            app.settingsRepository.setLastNotifiedUpdateTag(release.tagName)
        }
        return Result.success()
    }
}
