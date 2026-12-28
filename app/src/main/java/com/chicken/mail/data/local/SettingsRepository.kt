package com.chicken.mail.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.RefreshInterval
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
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val GMAIL_OAUTH_CLIENT_ID = stringPreferencesKey("gmail_oauth_client_id")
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
            dynamicMaterialYouColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            gmailOAuthClientId = prefs[Keys.GMAIL_OAUTH_CLIENT_ID] ?: ""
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

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setGmailOAuthClientId(clientId: String) {
        context.settingsDataStore.edit { it[Keys.GMAIL_OAUTH_CLIENT_ID] = clientId.trim() }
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
