package com.chicken.mail.data.model

/**
 * Sync / push cadence configurable by the user in Settings.
 */
enum class RefreshInterval(
    val label: String,
    val subtitle: String,
    val intervalMinutes: Long,
    val isPush: Boolean = false
) {
    INSTANT_PUSH(
        label = "Instant Push (IMAP IDLE)",
        subtitle = "Real-time notifications as emails arrive",
        intervalMinutes = 15L,
        isPush = true
    ),
    EVERY_15_MIN(
        label = "Every 15 minutes",
        subtitle = "Balanced battery and near-instant updates",
        intervalMinutes = 15L
    ),
    EVERY_30_MIN(
        label = "Every 30 minutes",
        subtitle = "Checks all unified accounts twice an hour",
        intervalMinutes = 30L
    ),
    EVERY_1_HOUR(
        label = "Every hour",
        subtitle = "Light background usage",
        intervalMinutes = 60L
    ),
    EVERY_2_HOURS(
        label = "Every 2 hours",
        subtitle = "Battery saver cadence",
        intervalMinutes = 120L
    ),
    EVERY_4_HOURS(
        label = "Every 4 hours",
        subtitle = "Minimal background refreshes",
        intervalMinutes = 240L
    ),
    MANUAL(
        label = "Manual only",
        subtitle = "Pull down to refresh when you want",
        intervalMinutes = 0L
    );

    companion object {
        fun fromName(name: String?): RefreshInterval =
            entries.firstOrNull { it.name == name } ?: INSTANT_PUSH
    }
}

/**
 * Notification quick action buttons users can customize in Settings.
 * Android displays up to 3 action buttons per notification.
 */
enum class NotificationQuickAction(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    REPLY(
        label = "Reply (with Quick Responses)",
        shortLabel = "Reply",
        description = "Inline text reply with your editable quick response chips"
    ),
    MARK_READ(
        label = "Mark as Read",
        shortLabel = "Mark read",
        description = "Clear unread state without opening the app"
    ),
    FLAG(
        label = "Flag / Star",
        shortLabel = "Flag",
        description = "Star this thread for follow-up"
    ),
    DELETE(
        label = "Delete",
        shortLabel = "Delete",
        description = "Move thread straight to Trash"
    ),
    ARCHIVE(
        label = "Archive",
        shortLabel = "Archive",
        description = "Archive thread out of the inbox"
    );

    companion object {
        val defaultActions = listOf(REPLY, MARK_READ, DELETE)
        const val MAX_NOTIFICATION_ACTIONS = 3

        fun fromSerialized(raw: String?): List<NotificationQuickAction> {
            if (raw.isNullOrBlank()) return defaultActions
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .distinct()
                .take(MAX_NOTIFICATION_ACTIONS)
            return parsed.ifEmpty { defaultActions }
        }
    }
}

data class AppSettings(
    val pushNotificationsEnabled: Boolean = true,
    val refreshInterval: RefreshInterval = RefreshInterval.INSTANT_PUSH,
    val notificationActions: List<NotificationQuickAction> = NotificationQuickAction.defaultActions,
    val quickResponses: List<String> = DEFAULT_QUICK_RESPONSES,
    val showQuickRepliesInChat: Boolean = true,
    val collapseQuotedText: Boolean = true,
    val dynamicMaterialYouColor: Boolean = true,
    val gmailOAuthClientId: String = ""
) {
    companion object {
        val DEFAULT_QUICK_RESPONSES = listOf(
            "Sounds good!",
            "Thanks, got it!",
            "On it — will follow up shortly.",
            "Can we chat later today?"
        )
    }
}
