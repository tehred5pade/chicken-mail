package com.chicken.mail.sync

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.RefreshInterval
import java.util.concurrent.TimeUnit

class SyncScheduler(private val context: Context) {

    fun applySchedule(settings: AppSettings, hasLiveImapAccounts: Boolean = false) {
        val workManager = WorkManager.getInstance(context)

        if (!settings.pushNotificationsEnabled && settings.refreshInterval == RefreshInterval.MANUAL) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            stopPushService()
            return
        }

        if (settings.refreshInterval == RefreshInterval.MANUAL) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            stopPushService()
            return
        }

        val intervalMinutes = settings.refreshInterval.intervalMinutes.coerceAtLeast(15L)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<EmailSyncWorker>(
            intervalMinutes,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )

        if (settings.pushNotificationsEnabled && settings.refreshInterval.isPush && hasLiveImapAccounts) {
            startPushService()
        } else {
            stopPushService()
        }
    }

    fun triggerImmediateSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<EmailSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun scheduleSnoozeOrSendWakeup(targetEpochMs: Long) {
        val delayMs = (targetEpochMs - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val request = OneTimeWorkRequestBuilder<SnoozeAndScheduleWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun ensurePeriodicTriageWorker() {
        val periodic = PeriodicWorkRequestBuilder<SnoozeAndScheduleWorker>(15L, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_TRIAGE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )
    }

    fun scheduleDailyUpdateCheck(enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_UPDATE_WORK)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<com.chicken.mail.update.UpdateCheckWorker>(
            24L,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_UPDATE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun startPushService() {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ImapIdlePushService::class.java).apply {
                    action = ImapIdlePushService.ACTION_REFRESH_LISTENERS
                }
            )
        }
    }

    private fun stopPushService() {
        runCatching {
            context.stopService(Intent(context, ImapIdlePushService::class.java))
        }
    }

    companion object {
        private const val UNIQUE_PERIODIC_WORK = "chicken_periodic_email_sync"
        private const val UNIQUE_TRIAGE_WORK = "chicken_snooze_and_schedule_triage"
        private const val UNIQUE_UPDATE_WORK = "chicken_daily_github_update_check"
    }
}
