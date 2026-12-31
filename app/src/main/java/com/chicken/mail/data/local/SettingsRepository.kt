package com.chicken.mail.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chicken.mail.data.model.AiProvider
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.RefreshInterval
import com.chicken.mail.data.model.SwipeAction
import com.chicken.mail.data.model.UiStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "chicken_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val PUSH_ENABLED = booleanPreferencesKey("push_enabled")
        val REFRESH_INTERVAL = stringPreferencesKey("refresh_interval")
        val NOTIFICATION_ACTIONS = stringPreferencesKey("notification_actions")
        val QUICK_RESPONSES = stringPreferencesKey("quick_responses")
        val SHOW_QUICK_REPLIES_IN_CHAT = booleanPreferencesKey("show_quick_replies_in_chat")
        val COLLAPSE_QUOTED_TEXT = booleanPreferencesKey("collapse_quoted_text")
        val UI_STYLE = stringPreferencesKey("ui_style")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val HIDE_IMAGES_UNLESS_APPROVED = booleanPreferencesKey("hide_images_unless_approved")
        val STRIP_TRACKERS = booleanPreferencesKey("strip_trackers")
        val SENDER_SCREENER = booleanPreferencesKey("sender_screener")
        val AUTO_BUNDLE_NEWSLETTERS = booleanPreferencesKey("auto_bundle_newsletters")
        val SWIPE_RIGHT_ACTION = stringPreferencesKey("swipe_right_action")
        val SWIPE_LEFT_ACTION = stringPreferencesKey("swipe_left_action")
        val UNDO_SEND_SECONDS = intPreferencesKey("undo_send_seconds")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_MODEL_NAME = stringPreferencesKey("ai_model_name")
        val AI_CUSTOM_BASE_URL = stringPreferencesKey("ai_custom_base_url")
        val GMAIL_OAUTH_CLIENT_ID = stringPreferencesKey("gmail_oauth_client_id")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
        val TRUSTED_IMAGE_SENDERS = stringSetPreferencesKey("trusted_image_senders")
        val HIDDEN_SIDEBAR_ITEMS = stringSetPreferencesKey("hidden_sidebar_items")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val rawQuickResponses = prefs[Keys.QUICK_RESPONSES]
        val quickResponses = if (rawQuickResponses == null) {
            AppSettings.DEFAULT_QUICK_RESPONSES
        } else {
            deserializeQuickResponses(rawQuickResponses)
        }

        AppSettings(
            pushNotificationsEnabled = prefs[Keys.PUSH_ENABLED] ?: true,
            refreshInterval = RefreshInterval.fromName(prefs[Keys.REFRESH_INTERVAL]),
            notificationActions = NotificationQuickAction.fromSerialized(prefs[Keys.NOTIFICATION_ACTIONS]),
            quickResponses = quickResponses,
            showQuickRepliesInChat = prefs[Keys.SHOW_QUICK_REPLIES_IN_CHAT] ?: true,
            collapseQuotedText = prefs[Keys.COLLAPSE_QUOTED_TEXT] ?: true,
            uiStyle = UiStyle.fromName(prefs[Keys.UI_STYLE]),
            dynamicMaterialYouColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            amoledBlackDarkTheme = prefs[Keys.AMOLED_BLACK] ?: false,
            blockRemoteImages = prefs[Keys.HIDE_IMAGES_UNLESS_APPROVED] ?: false,
            stripTrackersAndPixels = prefs[Keys.STRIP_TRACKERS] ?: true,
            senderScreenerEnabled = prefs[Keys.SENDER_SCREENER] ?: false,
            autoBundleNewsletters = prefs[Keys.AUTO_BUNDLE_NEWSLETTERS] ?: false,
            swipeRightAction = SwipeAction.fromName(prefs[Keys.SWIPE_RIGHT_ACTION], SwipeAction.TOGGLE_READ),
            swipeLeftAction = SwipeAction.fromName(prefs[Keys.SWIPE_LEFT_ACTION], SwipeAction.DELETE),
            undoSendDelaySeconds = prefs[Keys.UNDO_SEND_SECONDS] ?: 5,
            aiProvider = AiProvider.fromName(prefs[Keys.AI_PROVIDER]),
            aiModelName = prefs[Keys.AI_MODEL_NAME] ?: "",
            aiCustomBaseUrl = prefs[Keys.AI_CUSTOM_BASE_URL] ?: "",
            gmailOAuthClientId = prefs[Keys.GMAIL_OAUTH_CLIENT_ID] ?: "",
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            lastNotifiedUpdateTag = prefs[Keys.LAST_NOTIFIED_UPDATE_TAG] ?: "",
            trustedImageSenders = prefs[Keys.TRUSTED_IMAGE_SENDERS] ?: emptySet(),
            hiddenSidebarItems = prefs[Keys.HIDDEN_SIDEBAR_ITEMS] ?: emptySet()
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun setPushNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PUSH_ENABLED] = enabled }
    }

    suspend fun setRefreshInterval(interval: RefreshInterval) {
        context.settingsDataStore.edit { it[Keys.REFRESH_INTERVAL] = interval.name }
    }

    suspend fun setNotificationActions(actions: List<NotificationQuickAction>) {
        val normalized = actions.distinct().take(NotificationQuickAction.MAX_NOTIFICATION_ACTIONS)
            .ifEmpty { NotificationQuickAction.defaultActions }
        context.settingsDataStore.edit {
            it[Keys.NOTIFICATION_ACTIONS] = normalized.joinToString(",") { a -> a.name }
        }
    }

    suspend fun setQuickResponses(responses: List<String>) {
        val cleaned = responses.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        context.settingsDataStore.edit {
            it[Keys.QUICK_RESPONSES] = serializeQuickResponses(cleaned)
        }
    }

    suspend fun setShowQuickRepliesInChat(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_QUICK_REPLIES_IN_CHAT] = enabled }
    }

    suspend fun setCollapseQuotedText(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.COLLAPSE_QUOTED_TEXT] = enabled }
    }

    suspend fun setUiStyle(style: UiStyle) {
        context.settingsDataStore.edit { it[Keys.UI_STYLE] = style.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setBlockRemoteImages(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HIDE_IMAGES_UNLESS_APPROVED] = enabled }
    }

    suspend fun setStripTrackers(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.STRIP_TRACKERS] = enabled }
    }

    suspend fun setSenderScreenerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SENDER_SCREENER] = enabled }
    }

    suspend fun setAutoBundleNewsletters(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_BUNDLE_NEWSLETTERS] = enabled }
    }

    suspend fun setSwipeRightAction(action: SwipeAction) {
        context.settingsDataStore.edit { it[Keys.SWIPE_RIGHT_ACTION] = action.name }
    }

    suspend fun setSwipeLeftAction(action: SwipeAction) {
        context.settingsDataStore.edit { it[Keys.SWIPE_LEFT_ACTION] = action.name }
    }

    suspend fun setUndoSendDelaySeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.UNDO_SEND_SECONDS] = seconds.coerceIn(0, 30) }
    }

    suspend fun setAiProvider(provider: AiProvider) {
        context.settingsDataStore.edit { it[Keys.AI_PROVIDER] = provider.name }
    }

    suspend fun setAiModelName(model: String) {
        context.settingsDataStore.edit { it[Keys.AI_MODEL_NAME] = model.trim() }
    }

    suspend fun setAiCustomBaseUrl(baseUrl: String) {
        context.settingsDataStore.edit { it[Keys.AI_CUSTOM_BASE_URL] = baseUrl.trim() }
    }

    suspend fun setGmailOAuthClientId(clientId: String) {
        context.settingsDataStore.edit { it[Keys.GMAIL_OAUTH_CLIENT_ID] = clientId.trim() }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag }
    }

    suspend fun trustSenderForImages(senderEmail: String) {
        val clean = senderEmail.trim().lowercase()
        if (clean.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.TRUSTED_IMAGE_SENDERS] ?: emptySet()
            prefs[Keys.TRUSTED_IMAGE_SENDERS] = current + clean
        }
    }

    suspend fun clearTrustedImageSenders() {
        context.settingsDataStore.edit { it[Keys.TRUSTED_IMAGE_SENDERS] = emptySet() }
    }

    suspend fun setSidebarItemHidden(itemName: String, hidden: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_SIDEBAR_ITEMS] ?: emptySet()
            prefs[Keys.HIDDEN_SIDEBAR_ITEMS] = if (hidden) current + itemName else current - itemName
        }
    }

    companion object {
        private const val DELIMITER = "\u001F"

        fun serializeQuickResponses(responses: List<String>): String =
            responses.joinToString(DELIMITER)

        fun deserializeQuickResponses(raw: String): List<String> =
            if (raw.isBlank()) emptyList()
            else raw.split(DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }
    }
}
