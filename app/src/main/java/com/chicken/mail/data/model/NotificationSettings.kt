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
        label = "Smart Push (No persistent icon)",
        subtitle = "Instant sync while app is open + quiet 15m background checks",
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

/**
 * Customizable swipe gesture actions for inbox list rows.
 */
enum class SwipeAction(val label: String) {
    TOGGLE_READ("Mark Read / Unread"),
    ARCHIVE("Archive"),
    DELETE("Delete"),
    SNOOZE("Snooze"),
    FLAG("Flag / Star"),
    NONE("Off");

    companion object {
        fun fromName(name: String?, fallback: SwipeAction): SwipeAction =
            entries.firstOrNull { it.name == name } ?: fallback
    }
}

/**
 * Optional subscription-free AI provider: pure on-device extractor or Bring-Your-Own-Key (BYOK).
 */
enum class AiProvider(
    val label: String,
    val defaultModel: String,
    val defaultEndpoint: String,
    val requiresApiKey: Boolean
) {
    ON_DEVICE_ONLY(
        label = "On-Device Extractor (Free, Offline)",
        defaultModel = "local-heuristics",
        defaultEndpoint = "",
        requiresApiKey = false
    ),
    GEMINI(
        label = "Google Gemini (BYOK)",
        defaultModel = "gemini-2.5-flash",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta",
        requiresApiKey = true
    ),
    OPENAI(
        label = "OpenAI (BYOK)",
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1",
        requiresApiKey = true
    ),
    ANTHROPIC(
        label = "Anthropic Claude (BYOK)",
        defaultModel = "claude-3-5-haiku-latest",
        defaultEndpoint = "https://api.anthropic.com/v1",
        requiresApiKey = true
    ),
    LOCAL_OLLAMA(
        label = "Local Ollama / OpenAI-Compatible",
        defaultModel = "llama3.2",
        defaultEndpoint = "http://192.168.1.100:11434/v1",
        requiresApiKey = false
    );

    companion object {
        fun fromName(name: String?): AiProvider =
            entries.firstOrNull { it.name == name } ?: ON_DEVICE_ONLY
    }
}

enum class SidebarItem(val label: String) {
    ALL_INBOXES("All Inboxes"),
    SCREENER("Sender Screener"),
    NEWSLETTERS("Newsletters & Feeds"),
    SNOOZED("Snoozed"),
    FLAGGED("Flagged / Starred"),
    SENT("Sent"),
    ARCHIVE("Archive"),
    TRASH("Trash"),
    TEST_NOTIFICATION("Test push notification")
}

enum class UiStyle(
    val label: String,
    val subtitle: String
) {
    IOS_MAIL(
        label = "iOS Mail",
        subtitle = "Apple Mailboxes header, bottom status bar & iMessage bubbles"
    ),
    THUNDERBIRD(
        label = "Thunderbird",
        subtitle = "Thunderbird Android toolbar, account color rail, Material 3 FAB & drawer"
    );

    companion object {
        fun fromName(name: String?): UiStyle =
            entries.firstOrNull { it.name == name } ?: IOS_MAIL
    }
}

data class AppSettings(
    val pushNotificationsEnabled: Boolean = true,
    val refreshInterval: RefreshInterval = RefreshInterval.INSTANT_PUSH,
    val notificationActions: List<NotificationQuickAction> = NotificationQuickAction.defaultActions,
    val quickResponses: List<String> = DEFAULT_QUICK_RESPONSES,
    val showQuickRepliesInChat: Boolean = true,
    val collapseQuotedText: Boolean = true,
    val uiStyle: UiStyle = UiStyle.IOS_MAIL,
    val dynamicMaterialYouColor: Boolean = true,
    val amoledBlackDarkTheme: Boolean = false,
    /** When false (default), images load automatically in emails. When true, images stay hidden unless approved per email or sender. */
    val blockRemoteImages: Boolean = false,
    val stripTrackersAndPixels: Boolean = true,
    val senderScreenerEnabled: Boolean = false,
    val autoBundleNewsletters: Boolean = false,
    val swipeRightAction: SwipeAction = SwipeAction.TOGGLE_READ,
    val swipeLeftAction: SwipeAction = SwipeAction.DELETE,
    val undoSendDelaySeconds: Int = 5,
    val aiProvider: AiProvider = AiProvider.ON_DEVICE_ONLY,
    val aiModelName: String = "",
    val aiCustomBaseUrl: String = "",
    val gmailOAuthClientId: String = "",
    val autoCheckUpdates: Boolean = true,
    val lastNotifiedUpdateTag: String = "",
    val trustedImageSenders: Set<String> = emptySet(),
    val hiddenSidebarItems: Set<String> = emptySet()
) {
    companion object {
        val DEFAULT_QUICK_RESPONSES = listOf(
            "Sounds good!",
            "Thanks, got it!",
            "On it — will follow up shortly.",
            "Can we chat later today?"
        )
        val UNDO_SEND_OPTIONS = listOf(0, 5, 10, 20, 30)
    }
}
