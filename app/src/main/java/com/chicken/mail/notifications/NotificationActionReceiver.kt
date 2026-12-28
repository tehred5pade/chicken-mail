package com.chicken.mail.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.chicken.mail.ChickenApp
import com.chicken.mail.data.model.MailFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Processes inline Reply (with editable Quick Responses), Mark Read, Flag, Delete, and Archive
 * directly from the Android notification shade without launching the Activity.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getStringExtra(ChickenNotificationManager.EXTRA_THREAD_ID) ?: return
        val app = context.applicationContext as? ChickenApp ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ChickenNotificationManager.ACTION_MARK_READ -> {
                        app.mailRepository.markThreadRead(threadId, isRead = true)
                    }

                    ChickenNotificationManager.ACTION_FLAG -> {
                        val flagged = app.mailRepository.toggleFlag(threadId)
                        app.notificationManager.showActionFeedback(
                            threadId = threadId,
                            title = if (flagged) "Flagged" else "Unflagged",
                            subtitle = if (flagged) "Added to Starred & Flagged" else "Removed flag"
                        )
                    }

                    ChickenNotificationManager.ACTION_DELETE -> {
                        app.mailRepository.moveToFolder(threadId, MailFolder.TRASH)
                    }

                    ChickenNotificationManager.ACTION_ARCHIVE -> {
                        app.mailRepository.moveToFolder(threadId, MailFolder.ARCHIVE)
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
            } finally {
                pendingResult.finish()
            }
        }
    }
}
