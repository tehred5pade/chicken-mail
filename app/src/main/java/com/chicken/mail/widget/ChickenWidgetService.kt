package com.chicken.mail.widget

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.SpannableString
import android.text.style.StyleSpan
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.chicken.mail.ChickenApp
import com.chicken.mail.R
import com.chicken.mail.data.model.ThreadWithAccount
import com.chicken.mail.ui.components.formatRelativeTimestamp
import kotlinx.coroutines.runBlocking

class ChickenWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ChickenWidgetFactory(applicationContext)
}

private class ChickenWidgetFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<ThreadWithAccount> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val app = context.applicationContext as? ChickenApp ?: return
        items = runBlocking {
            app.database.emailDao().getUnifiedInboxSnapshot(limit = 20).map { it.toModel() }
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val row = items.getOrNull(position)
            ?: return RemoteViews(context.packageName, R.layout.widget_chicken_item)
        val thread = row.thread

        val views = RemoteViews(context.packageName, R.layout.widget_chicken_item)
        val senderText = if (thread.isUnread) {
            SpannableString(thread.primarySenderName).apply {
                setSpan(StyleSpan(Typeface.BOLD), 0, length, 0)
            }
        } else {
            thread.primarySenderName
        }

        views.setTextViewText(R.id.widget_item_sender, senderText)
        views.setTextViewText(R.id.widget_item_time, formatRelativeTimestamp(thread.latestTimestamp))
        views.setTextViewText(R.id.widget_item_subject, thread.subject)
        views.setTextViewText(R.id.widget_item_snippet, "${row.accountDisplayName} · ${thread.snippet}")
        views.setInt(R.id.widget_account_dot, "setBackgroundColor", row.accountColorHex.toInt())

        // Tapping content opens the text-message thread
        val openFill = Intent().apply {
            putExtra(ChickenInboxWidgetProvider.EXTRA_THREAD_ID, thread.id)
            putExtra(ChickenInboxWidgetProvider.EXTRA_ITEM_MODE, ChickenInboxWidgetProvider.MODE_OPEN)
        }
        views.setOnClickFillInIntent(R.id.widget_item_content, openFill)

        // Tapping ✓ archives directly from the home screen without opening the app
        val archiveFill = Intent().apply {
            putExtra(ChickenInboxWidgetProvider.EXTRA_THREAD_ID, thread.id)
            putExtra(ChickenInboxWidgetProvider.EXTRA_ITEM_MODE, ChickenInboxWidgetProvider.MODE_ARCHIVE)
        }
        views.setOnClickFillInIntent(R.id.widget_item_archive_btn, archiveFill)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = items.getOrNull(position)?.thread?.id?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
