package com.chicken.mail.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.chicken.mail.MainActivity
import com.chicken.mail.R
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.NotificationQuickAction

class ChickenNotificationManager(private val context: Context) {

    fun createChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val mailChannel = NotificationChannel(
            CHANNEL_INCOMING_MAIL,
            context.getString(R.string.notification_channel_mail_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_mail_desc)
            enableVibration(true)
            setShowBadge(true)
        }

        manager.createNotificationChannel(mailChannel)
        // Clean up legacy ongoing push service notification channel
        manager.deleteNotificationChannel(CHANNEL_PUSH_SERVICE)
    }

    fun showIncomingEmailNotification(
        account: EmailAccount,
        thread: EmailThread,
        message: EmailMessage,
        settings: AppSettings
    ) {
        if (!hasNotificationPermission()) return

        val notificationId = notificationIdFor(thread.id)

        // Deep-link straight into the text-message thread screen
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_THREAD_ID, thread.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeSenderName = message.senderName.ifBlank { message.senderEmail.ifBlank { "Unknown" } }
        val safeAccountName = account.displayName.ifBlank { account.emailAddress.ifBlank { "Me" } }
        val safeBody = com.chicken.mail.data.remote.EmailTextCleaner.formatForNotification(
            rawBody = message.bodyPlain,
            fallback = thread.subject.ifBlank { "(New email)" }
        )

        val senderPerson = Person.Builder()
            .setName(safeSenderName)
            .setKey(message.senderEmail.ifBlank { safeSenderName })
            .build()

        val mePerson = Person.Builder()
            .setName(safeAccountName)
            .setKey(account.emailAddress.ifBlank { safeAccountName })
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
            .setConversationTitle("${thread.subject.ifBlank { "(No subject)" }} · $safeAccountName")
            .addMessage(safeBody, message.timestamp, senderPerson)

        val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING_MAIL)
            .setSmallIcon(R.drawable.ic_chicken_notification)
            .setContentTitle(safeSenderName)
            .setContentText(safeBody)
            .setSubText(account.emailAddress)
            .setStyle(messagingStyle)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setGroup(GROUP_UNIFIED_MAIL)
            .setColor(account.colorHex.toInt())

        // Attach the user's configured Quick Actions (up to 3) in their preferred order
        settings.notificationActions
            .take(NotificationQuickAction.MAX_NOTIFICATION_ACTIONS)
            .forEachIndexed { idx, action ->
                builder.addAction(
                    buildNotificationAction(
                        action = action,
                        threadId = thread.id,
                        notificationId = notificationId,
                        requestCodeOffset = idx + 1,
                        quickResponses = settings.quickResponses
                    )
                )
            }

        runCatching { NotificationManagerCompat.from(context).notify(notificationId, builder.build()) }
    }

    fun showReplySentConfirmation(threadId: String, replyText: String) {
        if (!hasNotificationPermission()) return
        val notificationId = notificationIdFor(threadId)
        val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING_MAIL)
            .setSmallIcon(R.drawable.ic_chicken_notification)
            .setContentTitle("Reply sent")
            .setContentText(replyText)
            .setTimeoutAfter(2500L)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
    }

    fun showActionFeedback(threadId: String, title: String, subtitle: String) {
        if (!hasNotificationPermission()) return
        val notificationId = notificationIdFor(threadId)
        val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING_MAIL)
            .setSmallIcon(R.drawable.ic_chicken_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setTimeoutAfter(2000L)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
    }

    fun cancelThreadNotification(threadId: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationIdFor(threadId)) }
    }

    fun showUpdateAvailableNotification(release: com.chicken.mail.update.ReleaseInfo) {
        if (!hasNotificationPermission()) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE_DIALOG, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING_MAIL)
            .setSmallIcon(R.drawable.ic_chicken_notification)
            .setContentTitle("${release.title} is available")
            .setContentText("Tap to download and install ${release.apkFileName} from GitHub.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification) }
    }

    private fun buildNotificationAction(
        action: NotificationQuickAction,
        threadId: String,
        notificationId: Int,
        requestCodeOffset: Int,
        quickResponses: List<String>
    ): NotificationCompat.Action {
        val reqCode = notificationId * 10 + requestCodeOffset

        return when (action) {
            NotificationQuickAction.REPLY -> {
                val remoteInput = RemoteInput.Builder(KEY_DIRECT_REPLY_TEXT)
                    .setLabel("Reply like a text...")
                    .setChoices(quickResponses.take(5).toTypedArray())
                    .build()

                val intent = Intent(context, NotificationActionReceiver::class.java).apply {
                    this.action = ACTION_DIRECT_REPLY
                    putExtra(EXTRA_THREAD_ID, threadId)
                    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(context, reqCode, intent, flags)

                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_send,
                    action.shortLabel,
                    pendingIntent
                )
                    .addRemoteInput(remoteInput)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false)
                    .build()
            }

            NotificationQuickAction.MARK_READ -> simpleAction(
                actionName = ACTION_MARK_READ,
                iconRes = android.R.drawable.ic_menu_view,
                label = action.shortLabel,
                threadId = threadId,
                notificationId = notificationId,
                reqCode = reqCode,
                semanticAction = NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ
            )

            NotificationQuickAction.FLAG -> simpleAction(
                actionName = ACTION_FLAG,
                iconRes = android.R.drawable.btn_star_big_on,
                label = action.shortLabel,
                threadId = threadId,
                notificationId = notificationId,
                reqCode = reqCode,
                semanticAction = NotificationCompat.Action.SEMANTIC_ACTION_THUMBS_UP
            )

            NotificationQuickAction.DELETE -> simpleAction(
                actionName = ACTION_DELETE,
                iconRes = android.R.drawable.ic_menu_delete,
                label = action.shortLabel,
                threadId = threadId,
                notificationId = notificationId,
                reqCode = reqCode,
                semanticAction = NotificationCompat.Action.SEMANTIC_ACTION_DELETE
            )

            NotificationQuickAction.ARCHIVE -> simpleAction(
                actionName = ACTION_ARCHIVE,
                iconRes = android.R.drawable.ic_menu_save,
                label = action.shortLabel,
                threadId = threadId,
                notificationId = notificationId,
                reqCode = reqCode,
                semanticAction = NotificationCompat.Action.SEMANTIC_ACTION_ARCHIVE
            )
        }
    }

    private fun simpleAction(
        actionName: String,
        iconRes: Int,
        label: String,
        threadId: String,
        notificationId: Int,
        reqCode: Int,
        semanticAction: Int
    ): NotificationCompat.Action {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = actionName
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(iconRes, label, pendingIntent)
            .setSemanticAction(semanticAction)
            .setShowsUserInterface(false)
            .build()
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        const val CHANNEL_INCOMING_MAIL = "chicken_incoming_mail"
        const val CHANNEL_PUSH_SERVICE = "chicken_push_service"
        const val GROUP_UNIFIED_MAIL = "chicken_unified_group"

        const val ACTION_MARK_READ = "com.chicken.mail.ACTION_MARK_READ"
        const val ACTION_FLAG = "com.chicken.mail.ACTION_FLAG"
        const val ACTION_DELETE = "com.chicken.mail.ACTION_DELETE"
        const val ACTION_ARCHIVE = "com.chicken.mail.ACTION_ARCHIVE"
        const val ACTION_DIRECT_REPLY = "com.chicken.mail.ACTION_DIRECT_REPLY"

        const val KEY_DIRECT_REPLY_TEXT = "key_direct_reply_text"
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_OPEN_UPDATE_DIALOG = "extra_open_update_dialog"
        private const val UPDATE_NOTIFICATION_ID = 9050

        fun notificationIdFor(threadId: String): Int = (threadId.hashCode() and 0x7FFFFFFF) % 100_000 + 100
    }
}
