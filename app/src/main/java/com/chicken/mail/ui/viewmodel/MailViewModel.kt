package com.chicken.mail.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chicken.mail.ChickenApp
import com.chicken.mail.data.ai.ThreadInsights
import com.chicken.mail.data.model.AiProvider
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.data.model.RefreshInterval
import com.chicken.mail.data.model.ScheduledMessage
import com.chicken.mail.data.model.ScreenerDecision
import com.chicken.mail.data.model.SwipeAction
import com.chicken.mail.data.model.ThreadWithAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface InboxFilter {
    data object UnifiedInbox : InboxFilter
    data object Flagged : InboxFilter
    data class Folder(val folder: MailFolder) : InboxFilter
    data class SingleAccount(val accountId: String) : InboxFilter
}

data class PendingUndoSend(
    val id: String,
    val label: String,
    val remainingSeconds: Int
)

data class AccountLoadProgress(
    val accountId: String,
    val isLoadAll: Boolean,
    val loadedSoFar: Int = 0
)

data class UpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: com.chicken.mail.update.ReleaseInfo? = null,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadFraction: Float = -1f,
    val downloadedBytes: Long = 0L,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MailViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ChickenApp
    private val repo = app.mailRepository
    private val settingsRepo = app.settingsRepository
    private val credentialStore = app.credentialStore
    private val syncScheduler = app.syncScheduler

    private val _filter = MutableStateFlow<InboxFilter>(InboxFilter.UnifiedInbox)
    val filter: StateFlow<InboxFilter> = _filter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isLoadingOlderEmails = MutableStateFlow(false)
    val isLoadingOlderEmails: StateFlow<Boolean> = _isLoadingOlderEmails.asStateFlow()

    private val _loadingOlderTargetCount = MutableStateFlow<Int?>(null)
    val loadingOlderTargetCount: StateFlow<Int?> = _loadingOlderTargetCount.asStateFlow()

    private val _accountLoadProgress = MutableStateFlow<AccountLoadProgress?>(null)
    val accountLoadProgress: StateFlow<AccountLoadProgress?> = _accountLoadProgress.asStateFlow()
    private var accountLoadJob: Job? = null

    private val _pendingUndoSend = MutableStateFlow<PendingUndoSend?>(null)
    val pendingUndoSend: StateFlow<PendingUndoSend?> = _pendingUndoSend.asStateFlow()
    private var undoSendJob: Job? = null

    private val _updateUiState = MutableStateFlow(UpdateUiState())
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            val current = settingsRepo.getCurrentSettings()
            if (current.autoCheckUpdates) {
                checkForUpdates(manual = false)
            }
        }
    }

    val accounts: StateFlow<List<EmailAccount>> = repo.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val totalUnreadCount: StateFlow<Int> = repo.observeTotalUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val screenerCount: StateFlow<Int> = repo.observeScreenerCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val snoozedCount: StateFlow<Int> = repo.observeSnoozedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val newsletterCount: StateFlow<Int> = repo.observeNewsletterCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalLoadedMessages: StateFlow<Int> = repo.observeTotalLoadedMessageCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val loadedCountsByAccount: StateFlow<Map<String, Int>> = repo.observeLoadedCountsByAccount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val screenerThreads: StateFlow<List<ThreadWithAccount>> = repo.observeUnifiedInbox(MailFolder.SCREENER)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduledMessages: StateFlow<List<ScheduledMessage>> = repo.observePendingScheduledMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val summary = kotlinx.coroutines.withTimeoutOrNull(30_000L) {
                    repo.processDueSnoozedThreads()
                    repo.processDueScheduledMessages()
                    repo.syncAllAccounts(notifyNewMail = false)
                }
                val msg = when {
                    summary == null -> "Sync timed out — check connection and try again"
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

    fun loadMoreOlderEmails(count: Int) {
        if (_isLoadingOlderEmails.value) return
        viewModelScope.launch {
            _isLoadingOlderEmails.value = true
            _loadingOlderTargetCount.value = count
            try {
                val summary = repo.loadOlderEmails(count)
                val msg = when {
                    summary.errors.isNotEmpty() -> summary.errors.first()
                    summary.newMessageCount > 0 -> "Loaded ${summary.newMessageCount} older email(s)"
                    else -> "All available older emails are already loaded"
                }
                _snackbarEvents.emit(msg)
            } finally {
                _isLoadingOlderEmails.value = false
                _loadingOlderTargetCount.value = null
            }
        }
    }

    fun loadEmailsForAccount(accountId: String, targetCount: Int?) {
        if (_accountLoadProgress.value != null) return
        accountLoadJob = viewModelScope.launch {
            _accountLoadProgress.value = AccountLoadProgress(
                accountId = accountId,
                isLoadAll = targetCount == null,
                loadedSoFar = 0
            )
            try {
                val summary = repo.loadAccountEmails(
                    accountId = accountId,
                    targetCount = targetCount,
                    onProgress = { loaded ->
                        _accountLoadProgress.value = _accountLoadProgress.value?.copy(loadedSoFar = loaded)
                    }
                )
                val msg = when {
                    summary.errors.isNotEmpty() -> summary.errors.first()
                    summary.newMessageCount > 0 -> "Loaded ${summary.newMessageCount} email(s)"
                    else -> "All available emails are already loaded"
                }
                _snackbarEvents.emit(msg)
            } finally {
                _accountLoadProgress.value = null
            }
        }
    }

    fun cancelAccountEmailLoad() {
        accountLoadJob?.cancel()
        accountLoadJob = null
        _accountLoadProgress.value = null
    }

    fun updateAccountSignature(accountId: String, signature: String) {
        viewModelScope.launch {
            repo.updateAccountSignature(accountId, signature)
            _snackbarEvents.emit(if (signature.isBlank()) "Signature cleared" else "Signature saved")
        }
    }

    fun clearTrash() {
        viewModelScope.launch {
            val count = repo.clearTrash()
            _snackbarEvents.emit(if (count > 0) "Cleared $count conversation(s) from Trash" else "Trash cleared")
        }
    }

    fun markThreadRead(threadId: String, isRead: Boolean) {
        viewModelScope.launch {
            repo.markThreadRead(threadId, isRead, remoteSyncScope = app.appScope)
        }
    }

    fun markThreadReadIfUnread(threadId: String) {
        viewModelScope.launch {
            repo.markThreadReadIfUnread(threadId, remoteSyncScope = app.appScope)
        }
    }

    fun toggleFlag(threadId: String) {
        viewModelScope.launch {
            repo.toggleFlag(threadId, remoteSyncScope = app.appScope)
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch {
            repo.moveToFolder(threadId, MailFolder.TRASH, remoteSyncScope = app.appScope)
            _snackbarEvents.emit("Moved to Trash")
        }
    }

    fun archiveThread(threadId: String) {
        viewModelScope.launch {
            repo.moveToFolder(threadId, MailFolder.ARCHIVE, remoteSyncScope = app.appScope)
            _snackbarEvents.emit("Archived conversation")
        }
    }

    fun restoreToInbox(threadId: String) {
        viewModelScope.launch {
            repo.moveToFolder(threadId, MailFolder.INBOX, remoteSyncScope = app.appScope)
        }
    }

    fun snoozeThread(threadId: String, untilEpochMs: Long, label: String) {
        viewModelScope.launch {
            repo.snoozeThread(threadId, untilEpochMs)
            syncScheduler.scheduleSnoozeOrSendWakeup(untilEpochMs)
            _snackbarEvents.emit("Snoozed until $label")
        }
    }

    fun decideScreenedSender(senderEmail: String, senderName: String, decision: ScreenerDecision) {
        viewModelScope.launch {
            repo.decideScreenedSender(senderEmail, senderName, decision)
            val msg = when (decision) {
                ScreenerDecision.APPROVED -> "Approved $senderName → Inbox"
                ScreenerDecision.NEWSLETTER -> "Routed $senderName → Newsletters"
                ScreenerDecision.BLOCKED -> "Blocked $senderName permanently"
                ScreenerDecision.PENDING -> "Moved back to Screener"
            }
            _snackbarEvents.emit(msg)
        }
    }

    fun unsubscribeThread(threadId: String, onOpenBrowserFallback: (String) -> Unit) {
        viewModelScope.launch {
            val thread = repo.observeThreadWithAccount(threadId).firstOrNull()?.thread
            val res = repo.unsubscribeFromThread(threadId)
            res.onSuccess { msg ->
                _snackbarEvents.emit(msg)
            }.onFailure {
                val url = thread?.unsubscribeUrl.orEmpty()
                if (url.isNotBlank()) {
                    onOpenBrowserFallback(url)
                } else {
                    _snackbarEvents.emit(it.localizedMessage ?: "Unsubscribe failed")
                }
            }
        }
    }

    fun analyzeThread(threadId: String, onResult: (Result<ThreadInsights>) -> Unit) {
        viewModelScope.launch {
            onResult(repo.analyzeThread(threadId))
        }
    }

    /**
     * Dispatches a reply honoring the user's configured Undo Send delay (0–30s).
     */
    fun sendReply(threadId: String, body: String, onSent: () -> Unit = {}) {
        val delaySec = settings.value.undoSendDelaySeconds
        if (delaySec <= 0) {
            viewModelScope.launch {
                val result = repo.sendReply(threadId, body)
                if (result.isSuccess) onSent()
                else _snackbarEvents.emit(result.exceptionOrNull()?.localizedMessage ?: "Failed to send reply")
            }
            return
        }

        undoSendJob?.cancel()
        val pendingId = "reply_${System.currentTimeMillis()}"
        undoSendJob = viewModelScope.launch {
            for (sec in delaySec downTo 1) {
                _pendingUndoSend.value = PendingUndoSend(pendingId, "Sending reply", sec)
                delay(1000L)
            }
            _pendingUndoSend.value = null
            val result = repo.sendReply(threadId, body)
            if (result.isSuccess) onSent()
            else _snackbarEvents.emit(result.exceptionOrNull()?.localizedMessage ?: "Failed to send reply")
        }
    }

    fun cancelPendingUndoSend() {
        undoSendJob?.cancel()
        undoSendJob = null
        _pendingUndoSend.value = null
        viewModelScope.launch { _snackbarEvents.emit("Send canceled") }
    }

    fun scheduleReply(threadId: String, toAddress: String, subject: String, body: String, sendAtEpochMs: Long, label: String) {
        viewModelScope.launch {
            val acctId = accounts.value.firstOrNull { it.enabled }?.id ?: return@launch
            repo.scheduleOutgoingMessage(
                accountId = acctId,
                threadId = threadId,
                toAddress = toAddress,
                subject = subject,
                body = body,
                scheduledEpochMs = sendAtEpochMs
            )
            syncScheduler.scheduleSnoozeOrSendWakeup(sendAtEpochMs)
            _snackbarEvents.emit("Reply scheduled for $label")
        }
    }

    fun scheduleCompose(accountId: String, to: String, subject: String, body: String, sendAtEpochMs: Long, label: String, onScheduled: () -> Unit) {
        viewModelScope.launch {
            repo.scheduleOutgoingMessage(
                accountId = accountId,
                threadId = null,
                toAddress = to,
                subject = subject,
                body = body,
                scheduledEpochMs = sendAtEpochMs
            )
            syncScheduler.scheduleSnoozeOrSendWakeup(sendAtEpochMs)
            _snackbarEvents.emit("Email scheduled for $label")
            onScheduled()
        }
    }

    fun cancelScheduledMessage(id: String) {
        viewModelScope.launch {
            repo.cancelScheduledMessage(id)
            _snackbarEvents.emit("Scheduled message canceled")
        }
    }

    fun composeAndSend(
        accountId: String,
        to: String,
        subject: String,
        body: String,
        onSuccess: (String) -> Unit
    ) {
        val delaySec = settings.value.undoSendDelaySeconds
        if (delaySec <= 0) {
            viewModelScope.launch {
                val result = repo.composeAndSend(accountId, to, subject, body)
                if (result.isSuccess) {
                    _snackbarEvents.emit("Message sent!")
                    onSuccess(result.getOrThrow().id)
                } else {
                    _snackbarEvents.emit(result.exceptionOrNull()?.localizedMessage ?: "Could not send message")
                }
            }
            return
        }

        undoSendJob?.cancel()
        val pendingId = "compose_${System.currentTimeMillis()}"
        undoSendJob = viewModelScope.launch {
            for (sec in delaySec downTo 1) {
                _pendingUndoSend.value = PendingUndoSend(pendingId, "Sending to $to", sec)
                delay(1000L)
            }
            _pendingUndoSend.value = null
            val result = repo.composeAndSend(accountId, to, subject, body)
            if (result.isSuccess) {
                _snackbarEvents.emit("Message sent!")
                onSuccess(result.getOrThrow().id)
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
        viewModelScope.launch { settingsRepo.setNotificationActions(actions) }
    }

    fun setQuickResponses(responses: List<String>) {
        viewModelScope.launch { settingsRepo.setQuickResponses(responses) }
    }

    fun setShowQuickRepliesInChat(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShowQuickRepliesInChat(enabled) }
    }

    fun setCollapseQuotedText(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setCollapseQuotedText(enabled) }
    }

    fun setUiStyle(style: com.chicken.mail.data.model.UiStyle) {
        viewModelScope.launch { settingsRepo.setUiStyle(style) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAmoledBlack(enabled) }
    }

    fun setBlockRemoteImages(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBlockRemoteImages(enabled) }
    }

    fun setStripTrackers(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setStripTrackers(enabled) }
    }

    fun setSenderScreenerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setSenderScreenerEnabled(enabled) }
    }

    fun setAutoBundleNewsletters(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoBundleNewsletters(enabled) }
    }

    fun setSwipeRightAction(action: SwipeAction) {
        viewModelScope.launch { settingsRepo.setSwipeRightAction(action) }
    }

    fun setSwipeLeftAction(action: SwipeAction) {
        viewModelScope.launch { settingsRepo.setSwipeLeftAction(action) }
    }

    fun setUndoSendDelaySeconds(seconds: Int) {
        viewModelScope.launch { settingsRepo.setUndoSendDelaySeconds(seconds) }
    }

    fun setAiProvider(provider: AiProvider) {
        viewModelScope.launch { settingsRepo.setAiProvider(provider) }
    }

    fun setAiModelName(model: String) {
        viewModelScope.launch { settingsRepo.setAiModelName(model) }
    }

    fun setAiCustomBaseUrl(baseUrl: String) {
        viewModelScope.launch { settingsRepo.setAiCustomBaseUrl(baseUrl) }
    }

    fun saveAiApiKey(apiKey: String) {
        credentialStore.saveAiApiKey(apiKey)
        viewModelScope.launch { _snackbarEvents.emit("Saved AI API key securely on-device") }
    }

    fun getStoredAiApiKey(): String = credentialStore.getAiApiKey()

    fun setAutoCheckUpdates(enabled: Boolean) {
        if (!com.chicken.mail.BuildConfig.ENABLE_SELF_UPDATER) return
        viewModelScope.launch {
            settingsRepo.setAutoCheckUpdates(enabled)
            syncScheduler.scheduleDailyUpdateCheck(enabled)
        }
    }

    fun trustSenderForImages(senderEmail: String) {
        viewModelScope.launch {
            settingsRepo.trustSenderForImages(senderEmail)
            _snackbarEvents.emit("Always loading images from $senderEmail")
        }
    }

    fun clearTrustedImageSenders() {
        viewModelScope.launch {
            settingsRepo.clearTrustedImageSenders()
            _snackbarEvents.emit("Cleared trusted image senders")
        }
    }

    fun setSidebarItemVisible(item: com.chicken.mail.data.model.SidebarItem, visible: Boolean) {
        viewModelScope.launch {
            settingsRepo.setSidebarItemHidden(item.name, hidden = !visible)
        }
    }

    fun checkForUpdates(manual: Boolean, openDialogIfFound: Boolean = manual) {
        if (!com.chicken.mail.BuildConfig.ENABLE_SELF_UPDATER) return
        if (_updateUiState.value.isChecking || _updateUiState.value.isDownloading) return
        viewModelScope.launch {
            _updateUiState.value = _updateUiState.value.copy(
                isChecking = true,
                statusMessage = if (manual) "Checking GitHub releases…" else null,
                isError = false
            )
            val result = app.updateChecker.checkForUpdate(com.chicken.mail.BuildConfig.VERSION_NAME)
            result.onSuccess { release ->
                if (release != null) {
                    _updateUiState.value = UpdateUiState(
                        isChecking = false,
                        availableRelease = release,
                        showDialog = openDialogIfFound,
                        statusMessage = "New release ${release.tagName} available!"
                    )
                } else {
                    _updateUiState.value = UpdateUiState(
                        isChecking = false,
                        availableRelease = null,
                        showDialog = false,
                        statusMessage = if (manual) "You're up to date (v${com.chicken.mail.BuildConfig.VERSION_NAME})" else null
                    )
                    if (manual) {
                        _snackbarEvents.emit("Chicken v${com.chicken.mail.BuildConfig.VERSION_NAME} is up to date!")
                    }
                }
            }.onFailure { err ->
                _updateUiState.value = _updateUiState.value.copy(
                    isChecking = false,
                    statusMessage = if (manual) "Update check failed: ${err.localizedMessage}" else null,
                    isError = manual
                )
            }
        }
    }

    fun openUpdateDialog() {
        if (!com.chicken.mail.BuildConfig.ENABLE_SELF_UPDATER) return
        val current = _updateUiState.value
        if (current.availableRelease != null) {
            _updateUiState.value = current.copy(showDialog = true, statusMessage = null, isError = false)
        } else {
            checkForUpdates(manual = true, openDialogIfFound = true)
        }
    }

    fun dismissUpdateDialog() {
        _updateUiState.value = _updateUiState.value.copy(showDialog = false)
    }

    fun downloadAndInstallUpdate(
        onLaunchIntent: (android.content.Intent) -> Unit
    ) {
        if (!com.chicken.mail.BuildConfig.ENABLE_SELF_UPDATER) return
        val release = _updateUiState.value.availableRelease ?: return
        val installer = app.apkUpdateInstaller

        if (!installer.canRequestPackageInstalls()) {
            _updateUiState.value = _updateUiState.value.copy(
                statusMessage = "Allow \"Install unknown apps\" for Chicken, then tap Download & Install again.",
                isError = false
            )
            onLaunchIntent(installer.buildUnknownSourcesSettingsIntent())
            return
        }

        viewModelScope.launch {
            _updateUiState.value = _updateUiState.value.copy(
                isDownloading = true,
                downloadFraction = 0f,
                downloadedBytes = 0L,
                statusMessage = null,
                isError = false
            )
            val downloadRes = installer.downloadApk(release) { progress ->
                _updateUiState.value = _updateUiState.value.copy(
                    downloadFraction = progress.fraction,
                    downloadedBytes = progress.bytesRead
                )
            }
            downloadRes.onSuccess { apkFile ->
                _updateUiState.value = _updateUiState.value.copy(
                    isDownloading = false,
                    downloadFraction = 1f,
                    statusMessage = "Launching Android installer…"
                )
                onLaunchIntent(installer.buildInstallIntent(apkFile))
            }.onFailure { err ->
                _updateUiState.value = _updateUiState.value.copy(
                    isDownloading = false,
                    statusMessage = err.localizedMessage ?: "APK download failed",
                    isError = true
                )
            }
        }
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
