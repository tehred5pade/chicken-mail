package com.chicken.mail.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chicken.mail.ChickenApp
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.data.model.RefreshInterval
import com.chicken.mail.data.model.ThreadWithAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface InboxFilter {
    data object UnifiedInbox : InboxFilter
    data object Flagged : InboxFilter
    data class Folder(val folder: MailFolder) : InboxFilter
    data class SingleAccount(val accountId: String) : InboxFilter
}

@OptIn(ExperimentalCoroutinesApi::class)
class MailViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ChickenApp
    private val repo = app.mailRepository
    private val settingsRepo = app.settingsRepository
    private val syncScheduler = app.syncScheduler

    private val _filter = MutableStateFlow<InboxFilter>(InboxFilter.UnifiedInbox)
    val filter: StateFlow<InboxFilter> = _filter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val accounts: StateFlow<List<EmailAccount>> = repo.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val totalUnreadCount: StateFlow<Int> = repo.observeTotalUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val threads: StateFlow<List<ThreadWithAccount>> = combine(_filter, _searchQuery) { f, q -> f to q }
        .flatMapLatest { (currentFilter, query) ->
            if (query.isNotBlank()) {
                repo.searchUnified(query.trim())
            } else {
                when (currentFilter) {
                    InboxFilter.UnifiedInbox -> repo.observeUnifiedInbox(MailFolder.INBOX)
                    InboxFilter.Flagged -> repo.observeUnifiedFlagged()
                    is InboxFilter.Folder -> repo.observeUnifiedInbox(currentFilter.folder)
                    is InboxFilter.SingleAccount -> repo.observeAccountFolder(currentFilter.accountId, MailFolder.INBOX)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectFilter(newFilter: InboxFilter) {
        _filter.value = newFilter
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun observeThread(threadId: String): StateFlow<ThreadWithAccount?> =
        repo.observeThreadWithAccount(threadId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun observeMessages(threadId: String): StateFlow<List<EmailMessage>> =
        repo.observeMessages(threadId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshNow() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val summary = repo.syncAllAccounts(notifyNewMail = false)
                val msg = when {
                    summary.errors.isNotEmpty() -> summary.errors.first()
                    summary.newMessageCount > 0 -> "Synced ${summary.newMessageCount} new message(s)"
                    else -> "All inboxes up to date"
                }
                _snackbarEvents.emit(msg)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun markThreadRead(threadId: String, isRead: Boolean) {
        viewModelScope.launch {
            repo.markThreadRead(threadId, isRead)
        }
    }

    fun toggleFlag(threadId: String) {
        viewModelScope.launch {
            repo.toggleFlag(threadId)
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch {
            repo.moveToFolder(threadId, MailFolder.TRASH)
            _snackbarEvents.emit("Moved to Trash")
        }
    }

    fun archiveThread(threadId: String) {
        viewModelScope.launch {
            repo.moveToFolder(threadId, MailFolder.ARCHIVE)
            _snackbarEvents.emit("Archived conversation")
        }
    }

    fun restoreToInbox(threadId: String) {
        viewModelScope.launch {
            repo.moveToFolder(threadId, MailFolder.INBOX)
        }
    }

    fun sendReply(threadId: String, body: String, onSent: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repo.sendReply(threadId, body)
            if (result.isSuccess) {
                onSent()
            } else {
                _snackbarEvents.emit(result.exceptionOrNull()?.localizedMessage ?: "Failed to send reply")
            }
        }
    }

    fun composeAndSend(
        accountId: String,
        to: String,
        subject: String,
        body: String,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = repo.composeAndSend(accountId, to, subject, body)
            if (result.isSuccess) {
                val created = result.getOrThrow()
                _snackbarEvents.emit("Message sent!")
                onSuccess(created.id)
            } else {
                _snackbarEvents.emit(result.exceptionOrNull()?.localizedMessage ?: "Could not send message")
            }
        }
    }

    fun addImapAccount(
        displayName: String,
        email: String,
        password: String,
        imapHost: String,
        imapPort: Int,
        smtpHost: String,
        smtpPort: Int,
        useSsl: Boolean,
        colorHex: Long,
        skipTest: Boolean,
        onResult: (Result<EmailAccount>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.addImapAccount(
                displayName = displayName,
                emailAddress = email,
                password = password,
                imapHost = imapHost,
                imapPort = imapPort,
                smtpHost = smtpHost,
                smtpPort = smtpPort,
                useSsl = useSsl,
                colorHex = colorHex,
                skipConnectionTest = skipTest
            )
            if (res.isSuccess) {
                rescheduleSync()
                syncScheduler.triggerImmediateSync()
                _snackbarEvents.emit("Added $email to Unified Inbox!")
            }
            onResult(res)
        }
    }

    fun addGmailOAuthAccount(
        displayName: String,
        email: String,
        accessToken: String,
        refreshToken: String? = null,
        oauthClientId: String? = null,
        colorHex: Long
    ) {
        viewModelScope.launch {
            repo.addGmailOAuthAccount(
                displayName = displayName,
                emailAddress = email,
                accessToken = accessToken,
                refreshToken = refreshToken,
                oauthClientId = oauthClientId,
                colorHex = colorHex
            )
            rescheduleSync()
            syncScheduler.triggerImmediateSync()
            _snackbarEvents.emit("Connected Gmail: $email")
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            repo.removeAccount(accountId)
            if (_filter.value == InboxFilter.SingleAccount(accountId)) {
                _filter.value = InboxFilter.UnifiedInbox
            }
            rescheduleSync()
            _snackbarEvents.emit("Account removed")
        }
    }

    fun toggleAccountEnabled(account: EmailAccount, enabled: Boolean) {
        viewModelScope.launch {
            repo.toggleAccountEnabled(account, enabled)
            rescheduleSync()
        }
    }

    fun toggleAccountNotifications(account: EmailAccount, enabled: Boolean) {
        viewModelScope.launch {
            repo.toggleAccountNotifications(account, enabled)
        }
    }

    // --- Settings updates ---
    fun setPushNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setPushNotificationsEnabled(enabled)
            rescheduleSync()
        }
    }

    fun setRefreshInterval(interval: RefreshInterval) {
        viewModelScope.launch {
            settingsRepo.setRefreshInterval(interval)
            rescheduleSync()
            _snackbarEvents.emit("Refresh set to ${interval.label}")
        }
    }

    fun setNotificationActions(actions: List<NotificationQuickAction>) {
        viewModelScope.launch {
            settingsRepo.setNotificationActions(actions)
        }
    }

    fun setQuickResponses(responses: List<String>) {
        viewModelScope.launch {
            settingsRepo.setQuickResponses(responses)
        }
    }

    fun setShowQuickRepliesInChat(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShowQuickRepliesInChat(enabled) }
    }

    fun setCollapseQuotedText(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setCollapseQuotedText(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    }

    fun setGmailOAuthClientId(clientId: String) {
        viewModelScope.launch { settingsRepo.setGmailOAuthClientId(clientId) }
    }

    fun sendTestPushNotification() {
        viewModelScope.launch {
            val thread = repo.simulateIncomingPushEmail()
            if (thread != null) {
                _snackbarEvents.emit("Push notification sent! Pull down your notification shade to test actions.")
            } else {
                _snackbarEvents.emit("Add or enable an account first to test notifications.")
            }
        }
    }

    private suspend fun rescheduleSync() {
        val currentSettings = settingsRepo.getCurrentSettings()
        val hasImap = accounts.value.any { it.enabled && it.providerType == ProviderType.IMAP_SMTP }
        syncScheduler.applySchedule(currentSettings, hasLiveImapAccounts = hasImap)
    }
}
