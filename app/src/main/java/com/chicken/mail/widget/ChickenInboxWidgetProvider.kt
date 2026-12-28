package com.chicken.mail.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.chicken.mail.ChickenApp
import com.chicken.mail.MainActivity
import com.chicken.mail.R
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.notifications.ChickenNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Scrollable Android Home Screen Widget displaying Chicken's Unified Inbox with
 * one-tap Archive (✓) right from the home screen, plus Refresh & Compose shortcuts.
 */
class ChickenInboxWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as? ChickenApp ?: return

        when (intent.action) {
            ACTION_WIDGET_ITEM_ACTION -> {
                val threadId = intent.getStringExtra(EXTRA_THREAD_ID) ?: return
                val mode = intent.getStringExtra(EXTRA_ITEM_MODE) ?: MODE_OPEN
                if (mode == MODE_ARCHIVE) {
                    val pending = goAsync()
                    val handler = kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }
                    CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO + handler).launch {
                        try {
                            kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                                app.mailRepository.moveToFolder(
                                    threadId = threadId,
                                    folder = MailFolder.ARCHIVE,
                                    remoteSyncScope = app.appScope
                                )
                                notifyAllWidgets(context)
                            }
                        } catch (_: Throwable) {
                            // Never crash from widget broadcast
                        } finally {
                            runCatching { pending.finish() }
                        }
                    }
                } else {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(ChickenNotificationManager.EXTRA_THREAD_ID, threadId)
                    }
                    runCatching { context.startActivity(openIntent) }
                }
            }

            ACTION_WIDGET_REFRESH -> {
                app.syncScheduler.triggerImmediateSync()
                notifyAllWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_ITEM_ACTION = "com.chicken.mail.widget.ITEM_ACTION"
        const val ACTION_WIDGET_REFRESH = "com.chicken.mail.widget.REFRESH"
        const val EXTRA_THREAD_ID = "extra_widget_thread_id"
        const val EXTRA_ITEM_MODE = "extra_widget_item_mode"
        const val MODE_OPEN = "open"
        const val MODE_ARCHIVE = "archive"
        const val EXTRA_OPEN_COMPOSE = "extra_open_compose"

        fun notifyAllWidgets(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, ChickenInboxWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    @Suppress("DEPRECATION")
                    manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
                    ids.forEach { updateWidget(context, manager, it) }
                }
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_chicken_inbox)

            val serviceIntent = Intent(context, ChickenWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_list, serviceIntent)
            views.setEmptyView(R.id.widget_list, R.id.widget_empty)

            // Item click template (supports both opening chat thread AND 1-tap Archive ✓)
            val itemTemplate = Intent(context, ChickenInboxWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_ITEM_ACTION
            }
            val templateFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            val templatePending = PendingIntent.getBroadcast(context, appWidgetId, itemTemplate, templateFlags)
            views.setPendingIntentTemplate(R.id.widget_list, templatePending)

            // Header refresh button
            val refreshIntent = Intent(context, ChickenInboxWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 1000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

            // Header compose button
            val composeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_COMPOSE, true)
            }
            val composePending = PendingIntent.getActivity(
                context,
                appWidgetId + 2000,
                composeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_compose_btn, composePending)

            // Header title opens app
            val openAppPending = PendingIntent.getActivity(
                context,
                appWidgetId + 3000,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_logo, openAppPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
