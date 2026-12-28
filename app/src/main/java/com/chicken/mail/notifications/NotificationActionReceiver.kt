package com.chicken.mail.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.chicken.mail.ChickenApp
import com.chicken.mail.data.model.MailFolder
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Processes inline Reply (with editable Quick Responses), Mark Read, Flag, Delete, and Archive
 * directly from the Android notification shade without launching the Activity.
 *
 * Updates local DB + dismisses the notification immediately and dispatches remote server sync
 * safely so BroadcastReceiver's 10-second ANR window is never exceeded and errors never crash.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getStringExtra(ChickenNotificationManager.EXTRA_THREAD_ID) ?: return
        val app = context.applicationContext as? ChickenApp ?: return
        val action = intent.action ?: return

        // Dismiss immediately on delete/archive/mark-read so the shade feels instant
        if (action == ChickenNotificationManager.ACTION_DELETE ||
            action == ChickenNotificationManager.ACTION_ARCHIVE ||
            action == ChickenNotificationManager.ACTION_MARK_READ
        ) {
            app.notificationManager.cancelThreadNotification(threadId)
        }

        val pendingResult = goAsync()
        val handler = CoroutineExceptionHandler { _, _ -> }

        CoroutineScope(SupervisorJob() + Dispatchers.IO + handler).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    when (action) {
                        ChickenNotificationManager.ACTION_MARK_READ -> {
                            app.mailRepository.markThreadRead(
                                threadId = threadId,
                                isRead = true,
                                remoteSyncScope = app.appScope
                            )
                        }

                        ChickenNotificationManager.ACTION_FLAG -> {
                            val flagged = app.mailRepository.toggleFlag(
                                threadId = threadId,
                                remoteSyncScope = app.appScope
                            )
                            app.notificationManager.showActionFeedback(
                                threadId = threadId,
                                title = if (flagged) "Flagged" else "Unflagged",
                                subtitle = if (flagged) "Added to Starred & Flagged" else "Removed flag"
                            )
                        }

                        ChickenNotificationManager.ACTION_DELETE -> {
                            app.mailRepository.moveToFolder(
                                threadId = threadId,
                                folder = MailFolder.TRASH,
                                remoteSyncScope = app.appScope
                            )
                        }

                        ChickenNotificationManager.ACTION_ARCHIVE -> {
                            app.mailRepository.moveToFolder(
                                threadId = threadId,
                                folder = MailFolder.ARCHIVE,
                                remoteSyncScope = app.appScope
                            )
                        }

                        ChickenNotificationManager.ACTION_DIRECT_REPLY -> {
                            val replyText = RemoteInput.getResultsFromIntent(intent)
                                ?.getCharSequence(ChickenNotificationManager.KEY_DIRECT_REPLY_TEXT)
                                ?.toString()
                                ?.trim()
                                .orEmpty()
                            if (replyText.isNotEmpty()) {
                                val result = app.mailRepository.sendReply(threadId, replyText)
                                if (result.isSuccess) {
                                    app.notificationManager.showReplySentConfirmation(threadId, replyText)
                                } else {
                                    app.notificationManager.showActionFeedback(
                                        threadId = threadId,
                                        title = "Reply failed",
                                        subtitle = result.exceptionOrNull()?.localizedMessage ?: "Check connection"
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Never crash the app from a background notification action
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
