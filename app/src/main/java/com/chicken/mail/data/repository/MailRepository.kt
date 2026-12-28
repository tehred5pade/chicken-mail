package com.chicken.mail.data.repository

import com.chicken.mail.data.ai.ThreadInsights
import com.chicken.mail.data.ai.ThreadIntelligenceEngine
import com.chicken.mail.data.local.CredentialStore
import com.chicken.mail.data.local.EmailDao
import com.chicken.mail.data.local.SettingsRepository
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.data.model.ScheduledMessage
import com.chicken.mail.data.model.ScheduledSendStatus
import com.chicken.mail.data.model.ScreenedSender
import com.chicken.mail.data.model.ScreenerDecision
import com.chicken.mail.data.model.ThreadWithAccount
import com.chicken.mail.data.privacy.UnsubscribeClient
import com.chicken.mail.data.remote.GmailApiClient
import com.chicken.mail.data.remote.ImapSmtpClient
import com.chicken.mail.notifications.ChickenNotificationManager
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class SyncSummary(
    val newMessageCount: Int,
    val errors: List<String> = emptyList()
)

class MailRepository(
    private val dao: EmailDao,
    private val credentialStore: CredentialStore,
    private val settingsRepository: SettingsRepository,
    private val gmailApiClient: GmailApiClient,
    private val imapSmtpClient: ImapSmtpClient,
    private val notificationManager: ChickenNotificationManager,
    private val intelligenceEngine: ThreadIntelligenceEngine = ThreadIntelligenceEngine(),
    private val onInboxChanged: () -> Unit = {}
) {
    fun observeAccounts(): Flow<List<EmailAccount>> = dao.observeAccounts()

    fun observeTotalUnreadCount(): Flow<Int> = dao.observeTotalUnreadCount()

    fun observeScreenerCount(): Flow<Int> = dao.observeScreenerCount()

    fun observeSnoozedCount(): Flow<Int> = dao.observeSnoozedCount()

    fun observeNewsletterCount(): Flow<Int> = dao.observeNewsletterCount()

    fun observeTotalLoadedMessageCount(): Flow<Int> = dao.observeTotalLoadedMessageCount()

    fun observeLoadedCountsByAccount(): Flow<Map<String, Int>> =
        dao.observeLoadedCountsByAccount().map { list -> list.associate { it.accountId to it.count } }

    private val imapOffsetByAccount = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val gmailNextPageByAccount = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun observeUnifiedInbox(folder: MailFolder): Flow<List<ThreadWithAccount>> =
        dao.observeUnifiedThreadsByFolder(folder).map { list -> list.map { it.toModel() } }

    fun observeUnifiedFlagged(): Flow<List<ThreadWithAccount>> =
        dao.observeUnifiedFlaggedThreads().map { list -> list.map { it.toModel() } }

    fun observeAccountFolder(accountId: String, folder: MailFolder): Flow<List<ThreadWithAccount>> =
        dao.observeAccountThreadsByFolder(accountId, folder).map { list -> list.map { it.toModel() } }

    fun searchUnified(query: String): Flow<List<ThreadWithAccount>> =
        dao.searchUnifiedThreads(query).map { list -> list.map { it.toModel() } }

    fun observeThreadWithAccount(threadId: String): Flow<ThreadWithAccount?> =
        dao.observeThreadWithAccount(threadId).map { it?.toModel() }

    fun observeMessages(threadId: String): Flow<List<EmailMessage>> =
        dao.observeMessagesForThread(threadId)

    fun observeScreenedSenders(): Flow<List<ScreenedSender>> = dao.observeScreenedSenders()

    fun observePendingScheduledMessages(): Flow<List<ScheduledMessage>> =
        dao.observePendingScheduledMessages()

    suspend fun purgeDemoAccounts() {
        dao.deleteDemoAccounts()
        onInboxChanged()
    }

    suspend fun addImapAccount(
        displayName: String,
        emailAddress: String,
        password: String,
        imapHost: String,
        imapPort: Int,
        smtpHost: String,
        smtpPort: Int,
        useSsl: Boolean,
        colorHex: Long,
        skipConnectionTest: Boolean = false
    ): Result<EmailAccount> {
        val cleanPassword = ImapSmtpClient.normalizePassword(password, imapHost)
        if (!skipConnectionTest) {
            val test = imapSmtpClient.testConnection(emailAddress, cleanPassword, imapHost, imapPort, useSsl)
            if (test.isFailure) return Result.failure(test.exceptionOrNull()!!)
        }
        val account = EmailAccount(
            id = "imap_${UUID.randomUUID().toString().take(8)}",
            displayName = displayName.ifBlank { emailAddress.substringBefore("@") },
            emailAddress = emailAddress.trim(),
            providerType = ProviderType.IMAP_SMTP,
            colorHex = colorHex,
            imapHost = imapHost.trim(),
            imapPort = imapPort,
            smtpHost = smtpHost.trim(),
            smtpPort = smtpPort,
            useSsl = useSsl
        )
        credentialStore.savePassword(account.id, cleanPassword)
        dao.upsertAccount(account)
        onInboxChanged()
        return Result.success(account)
    }

    suspend fun addGmailOAuthAccount(
        displayName: String,
        emailAddress: String,
        accessToken: String,
        refreshToken: String? = null,
        oauthClientId: String? = null,
        colorHex: Long
    ): EmailAccount {
        val account = EmailAccount(
            id = "gmail_${emailAddress.lowercase().hashCode().toUInt()}",
            displayName = displayName.ifBlank { emailAddress.substringBefore("@") },
            emailAddress = emailAddress.trim(),
            providerType = ProviderType.GMAIL_OAUTH,
            colorHex = colorHex
        )
        credentialStore.saveAccessToken(account.id, accessToken)
        if (!refreshToken.isNullOrBlank()) credentialStore.saveRefreshToken(account.id, refreshToken)
        if (!oauthClientId.isNullOrBlank()) credentialStore.saveOAuthClientId(account.id, oauthClientId)
        dao.upsertAccount(account)
        onInboxChanged()
        return account
    }

    suspend fun removeAccount(accountId: String) {
        credentialStore.clearAccount(accountId)
        imapOffsetByAccount.remove(accountId)
        gmailNextPageByAccount.remove(accountId)
        dao.deleteAccount(accountId)
        onInboxChanged()
    }

    suspend fun toggleAccountEnabled(account: EmailAccount, enabled: Boolean) {
        dao.updateAccount(account.copy(enabled = enabled))
        onInboxChanged()
    }

    suspend fun toggleAccountNotifications(account: EmailAccount, enabled: Boolean) {
        dao.updateAccount(account.copy(notificationsEnabled = enabled))
    }

    suspend fun updateAccountSignature(accountId: String, signature: String) {
        dao.updateAccountSignature(accountId, signature.trim())
    }

    suspend fun syncAllAccounts(notifyNewMail: Boolean = true): SyncSummary = coroutineScope {
        val accounts = dao.getEnabledAccounts()
        val settings = settingsRepository.getCurrentSettings()

        val perAccountResults = accounts.map { account ->
            async {
                syncSingleAccount(account, settings, notifyNewMail)
            }
        }.map { it.await() }

        val totalNew = perAccountResults.sumOf { it.newMessageCount }
        val errors = perAccountResults.flatMap { it.errors }
        onInboxChanged()
        SyncSummary(totalNew, errors)
    }

    private suspend fun syncSingleAccount(
        account: EmailAccount,
        settings: com.chicken.mail.data.model.AppSettings,
        notifyNewMail: Boolean
    ): SyncSummary {
        val client = when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient
            ProviderType.IMAP_SMTP -> imapSmtpClient
            ProviderType.DEMO -> return SyncSummary(0)
        }

        val existingIds = dao.getExistingMessageIds(account.id).toSet()
        val cachedIds = dao.getCachedMessageIds(account.id).toSet()
        val result = client.syncRecentMail(
            account = account,
            maxThreads = 25,
            skipMessageIds = cachedIds,
            offsetFromNewest = 0
        )
        if (result.error != null) {
            return SyncSummary(0, listOf("${account.emailAddress}: ${result.error}"))
        }

        if (!result.nextPageToken.isNullOrBlank() && !gmailNextPageByAccount.containsKey(account.id)) {
            gmailNextPageByAccount[account.id] = result.nextPageToken
        }

        // Fast-path flag refresh for cached messages without re-downloading MIME bodies
        if (result.flagUpdates.isNotEmpty()) {
            val byThread = result.flagUpdates.groupBy { it.threadId }
            byThread.forEach { (threadId, updates) ->
                val anyUnread = updates.any { !it.isRead }
                val anyFlagged = updates.any { it.isFlagged }
                dao.updateThreadFlags(threadId, isUnread = anyUnread, isFlagged = anyFlagged)
                updates.forEach { u -> dao.setSingleMessageRead(u.messageId, u.isRead) }
            }
        }

        val routedThreads = result.threads.map { incoming ->
            routeIncomingThread(incoming, settings.senderScreenerEnabled, settings.autoBundleNewsletters)
        }

        if (routedThreads.isNotEmpty()) dao.upsertThreads(routedThreads)
        if (result.messages.isNotEmpty()) dao.upsertMessages(result.messages)
        dao.updateLastSync(account.id, System.currentTimeMillis())

        val brandNewIncoming = result.messages.filter { msg ->
            msg.id !in existingIds && !msg.isFromMe && !msg.isRead
        }

        if (notifyNewMail && settings.pushNotificationsEnabled && account.notificationsEnabled) {
            for (msg in brandNewIncoming.take(5)) {
                val thread = routedThreads.firstOrNull { it.id == msg.threadId } ?: continue
                if (thread.folder == MailFolder.TRASH || thread.folder == MailFolder.SCREENER) continue
                notificationManager.showIncomingEmailNotification(
                    account = account,
                    thread = thread,
                    message = msg,
                    settings = settings
                )
            }
        }
        return SyncSummary(brandNewIncoming.size)
    }

    /**
     * Loads an additional [additionalCount] (e.g. 100, 500, or 1000) older emails per enabled account
     * so search and history cover deeper mail without slowing down normal refreshes.
     */
    suspend fun loadOlderEmails(additionalCount: Int): SyncSummary = coroutineScope {
        val accounts = dao.getEnabledAccounts()
        val results = accounts.map { account ->
            async { loadAccountEmails(account.id, additionalCount) }
        }.map { it.await() }

        val totalAdded = results.sumOf { it.newMessageCount }
        val errors = results.flatMap { it.errors }
        onInboxChanged()
        SyncSummary(totalAdded, errors)
    }

    /**
     * Loads [targetCount] older emails (e.g. 500) or ALL remaining emails ([targetCount] == null)
     * for a single account in fast 250-message batches, saving after every batch so progress is live.
     */
    suspend fun loadAccountEmails(
        accountId: String,
        targetCount: Int?,
        onProgress: (loadedSoFar: Int) -> Unit = {}
    ): SyncSummary {
        val account = dao.getAccountById(accountId)
            ?: return SyncSummary(0, listOf("Account not found"))
        val settings = settingsRepository.getCurrentSettings()
        val client = when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient
            ProviderType.IMAP_SMTP -> imapSmtpClient
            ProviderType.DEMO -> return SyncSummary(0)
        }

        var totalAdded = 0
        var remaining = targetCount ?: Int.MAX_VALUE
        val batchSize = 250

        while (remaining > 0) {
            val chunk = remaining.coerceAtMost(batchSize)
            val existingIds = dao.getExistingMessageIds(account.id).toSet()
            val loadedCount = dao.getLoadedMessageCountForAccount(account.id)
            val currentOffset = imapOffsetByAccount[account.id] ?: loadedCount.coerceAtLeast(25)
            val pageToken = gmailNextPageByAccount[account.id]

            val res = client.syncRecentMail(
                account = account,
                maxThreads = chunk,
                skipMessageIds = existingIds,
                offsetFromNewest = currentOffset,
                pageToken = pageToken
            )
            if (res.error != null) {
                onInboxChanged()
                return SyncSummary(totalAdded, listOf("${account.emailAddress}: ${res.error}"))
            }

            imapOffsetByAccount[account.id] = currentOffset + chunk
            if (!res.nextPageToken.isNullOrBlank()) {
                gmailNextPageByAccount[account.id] = res.nextPageToken
            }

            val routedThreads = res.threads.map { incoming ->
                routeIncomingThread(incoming, settings.senderScreenerEnabled, settings.autoBundleNewsletters)
            }
            if (routedThreads.isNotEmpty()) dao.upsertThreads(routedThreads)
            if (res.messages.isNotEmpty()) dao.upsertMessages(res.messages)

            val newlyAdded = res.messages.count { it.id !in existingIds }
            totalAdded += newlyAdded
            onProgress(totalAdded)
            onInboxChanged()

            if (targetCount != null) {
                remaining -= chunk
            }
            if (!res.hasMoreOnServer) break
        }

        return SyncSummary(totalAdded)
    }

    private suspend fun routeIncomingThread(
        incoming: EmailThread,
        screenerEnabled: Boolean,
        autoBundleNewsletters: Boolean
    ): EmailThread {
        // Preserve local Snoozed / Archived / Trashed state if we already know this thread
        val existing = dao.getThreadById(incoming.id)
        if (existing != null && existing.folder != MailFolder.INBOX) {
            return incoming.copy(
                folder = existing.folder,
                snoozedUntilEpochMs = existing.snoozedUntilEpochMs
            )
        }

        val senderEmail = incoming.primarySenderEmail.lowercase()
        val screened = dao.getScreenedSender(senderEmail)

        val targetFolder = when {
            screened?.decision == ScreenerDecision.BLOCKED -> MailFolder.TRASH
            screened?.decision == ScreenerDecision.NEWSLETTER -> MailFolder.NEWSLETTERS
            screened?.decision == ScreenerDecision.APPROVED ->
                if (autoBundleNewsletters && incoming.isNewsletter) MailFolder.NEWSLETTERS else MailFolder.INBOX
            screenerEnabled && existing == null -> {
                dao.upsertScreenedSender(
                    ScreenedSender(
                        senderEmail = senderEmail,
                        senderName = incoming.primarySenderName,
                        decision = ScreenerDecision.PENDING
                    )
                )
                MailFolder.SCREENER
            }
            autoBundleNewsletters && incoming.isNewsletter -> MailFolder.NEWSLETTERS
            else -> MailFolder.INBOX
        }

        return incoming.copy(folder = targetFolder)
    }

    suspend fun decideScreenedSender(
        senderEmail: String,
        senderName: String,
        decision: ScreenerDecision
    ) {
        val normalized = senderEmail.trim().lowercase()
        dao.upsertScreenedSender(
            ScreenedSender(
                senderEmail = normalized,
                senderName = senderName,
                decision = decision,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        val destination = when (decision) {
            ScreenerDecision.APPROVED -> MailFolder.INBOX
            ScreenerDecision.NEWSLETTER -> MailFolder.NEWSLETTERS
            ScreenerDecision.BLOCKED -> MailFolder.TRASH
            ScreenerDecision.PENDING -> MailFolder.SCREENER
        }
        dao.moveScreenedThreadsBySender(normalized, destination)
        onInboxChanged()
    }

    // --- Snooze ---
    suspend fun snoozeThread(threadId: String, untilEpochMs: Long) {
        dao.snoozeThread(threadId, untilEpochMs)
        notificationManager.cancelThreadNotification(threadId)
        onInboxChanged()
    }

    suspend fun processDueSnoozedThreads(): Int {
        val now = System.currentTimeMillis()
        val due = dao.getDueSnoozedThreads(now)
        if (due.isEmpty()) return 0

        val settings = settingsRepository.getCurrentSettings()
        for (thread in due) {
            dao.upsertThread(
                thread.copy(
                    folder = MailFolder.INBOX,
                    snoozedUntilEpochMs = 0L,
                    isUnread = true,
                    latestTimestamp = now
                )
            )
            if (settings.pushNotificationsEnabled) {
                val account = dao.getAccountById(thread.accountId) ?: continue
                val latestMsg = dao.getMessagesForThread(thread.id).lastOrNull() ?: continue
                notificationManager.showIncomingEmailNotification(
                    account = account,
                    thread = thread.copy(subject = "⏰ Snoozed: ${thread.subject}"),
                    message = latestMsg,
                    settings = settings
                )
            }
        }
        onInboxChanged()
        return due.size
    }

    // --- Send Later (Scheduled Messages) ---
    suspend fun scheduleOutgoingMessage(
        accountId: String,
        threadId: String?,
        toAddress: String,
        subject: String,
        body: String,
        scheduledEpochMs: Long
    ): ScheduledMessage {
        val msg = ScheduledMessage(
            id = "sched_${UUID.randomUUID().toString().take(10)}",
            accountId = accountId,
            threadId = threadId,
            toAddress = toAddress.trim(),
            subject = subject.trim().ifBlank { "(No subject)" },
            body = body.trim(),
            scheduledEpochMs = scheduledEpochMs,
            status = ScheduledSendStatus.PENDING
        )
        dao.upsertScheduledMessage(msg)
        return msg
    }

    suspend fun cancelScheduledMessage(id: String) {
        dao.updateScheduledMessageStatus(id, ScheduledSendStatus.CANCELED)
    }

    suspend fun processDueScheduledMessages(): Int {
        val due = dao.getDueScheduledMessages(System.currentTimeMillis())
        var sentCount = 0
        for (item in due) {
            val res = if (!item.threadId.isNullOrBlank()) {
                sendReply(item.threadId, item.body).map { Unit }
            } else {
                composeAndSend(item.accountId, item.toAddress, item.subject, item.body).map { Unit }
            }
            if (res.isSuccess) {
                dao.updateScheduledMessageStatus(item.id, ScheduledSendStatus.SENT)
                sentCount++
            }
        }
        return sentCount
    }

    // --- One-Tap Unsubscribe ---
    suspend fun unsubscribeFromThread(threadId: String): Result<String> {
        val thread = dao.getThreadById(threadId)
            ?: return Result.failure(IllegalStateException("Thread not found"))

        if (thread.unsubscribeOneClick && thread.unsubscribeUrl.isNotBlank()) {
            return UnsubscribeClient.executeOneClickUnsubscribe(thread.unsubscribeUrl)
                .map {
                    dao.setThreadFolder(threadId, MailFolder.ARCHIVE)
                    onInboxChanged()
                    "Unsubscribed via RFC 8058 one-click & archived!"
                }
        }
        if (thread.unsubscribeMailto.isNotBlank()) {
            val sendRes = composeAndSend(
                accountId = thread.accountId,
                toAddress = thread.unsubscribeMailto,
                subject = "Unsubscribe",
                body = "Please unsubscribe me from this mailing list."
            )
            return sendRes.map {
                dao.setThreadFolder(threadId, MailFolder.ARCHIVE)
                onInboxChanged()
                "Sent unsubscribe email to ${thread.unsubscribeMailto}"
            }
        }
        return Result.failure(IllegalStateException("Open browser URL to finish unsubscribing"))
    }

    // --- Thread AI / On-Device Summary & Extraction ---
    suspend fun analyzeThread(threadId: String): Result<ThreadInsights> {
        val thread = dao.getThreadById(threadId)
            ?: return Result.failure(IllegalStateException("Thread not found"))
        val messages = dao.getMessagesForThread(threadId)
        val settings = settingsRepository.getCurrentSettings()
        val apiKey = credentialStore.getAiApiKey()

        return runCatching {
            intelligenceEngine.analyzeThread(
                subject = thread.subject,
                messages = messages,
                provider = settings.aiProvider,
                apiKey = apiKey,
                customModel = settings.aiModelName,
                customBaseUrl = settings.aiCustomBaseUrl
            )
        }
    }

    suspend fun sendReply(threadId: String, bodyText: String): Result<EmailMessage> {
        val rawBody = bodyText.trim()
        if (rawBody.isEmpty()) return Result.failure(IllegalArgumentException("Reply cannot be empty"))

        val thread = dao.getThreadById(threadId)
            ?: return Result.failure(IllegalStateException("Thread not found"))
        val account = dao.getAccountById(thread.accountId)
            ?: return Result.failure(IllegalStateException("Account not found"))

        val finalBody = appendSignature(rawBody, account.signature)
        val toAddress = thread.primarySenderEmail
        val remoteSendId = when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.sendReply(account, thread, toAddress, finalBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.IMAP_SMTP -> imapSmtpClient.sendReply(account, thread, toAddress, finalBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.DEMO -> "local_${System.currentTimeMillis()}"
        }

        val now = System.currentTimeMillis()
        val outgoing = EmailMessage(
            id = "m_${UUID.randomUUID().toString().take(12)}",
            threadId = thread.id,
            accountId = account.id,
            remoteMessageId = remoteSendId,
            senderName = account.displayName,
            senderEmail = account.emailAddress,
            recipientEmails = toAddress,
            subject = if (thread.subject.startsWith("Re:", true)) thread.subject else "Re: ${thread.subject}",
            bodyPlain = finalBody,
            timestamp = now,
            isFromMe = true,
            isRead = true
        )

        dao.upsertMessage(outgoing)
        dao.upsertThread(
            thread.copy(
                snippet = "You: $rawBody".take(140),
                latestTimestamp = now,
                isUnread = false,
                messageCount = thread.messageCount + 1
            )
        )
        onInboxChanged()
        return Result.success(outgoing)
    }

    suspend fun composeAndSend(
        accountId: String,
        toAddress: String,
        subject: String,
        body: String
    ): Result<EmailThread> {
        val account = dao.getAccountById(accountId)
            ?: return Result.failure(IllegalStateException("Account not found"))
        val cleanTo = toAddress.trim()
        val cleanSubject = subject.trim().ifBlank { "(No subject)" }
        val rawBody = body.trim()
        val finalBody = appendSignature(rawBody, account.signature)

        val remoteId = when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.sendNewEmail(account, cleanTo, cleanSubject, finalBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.IMAP_SMTP -> imapSmtpClient.sendNewEmail(account, cleanTo, cleanSubject, finalBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.DEMO -> "local_${System.currentTimeMillis()}"
        }

        val now = System.currentTimeMillis()
        val threadId = "t_${UUID.randomUUID().toString().take(10)}"
        val recipientName = cleanTo.substringBefore("@").replaceFirstChar { it.uppercase() }
        val newThread = EmailThread(
            id = threadId,
            accountId = account.id,
            remoteThreadId = remoteId,
            subject = cleanSubject,
            snippet = "You: $rawBody".take(140),
            primarySenderName = recipientName,
            primarySenderEmail = cleanTo,
            participantsSummary = recipientName,
            latestTimestamp = now,
            isUnread = false,
            folder = MailFolder.SENT,
            messageCount = 1
        )
        val newMsg = EmailMessage(
            id = "m_${UUID.randomUUID().toString().take(12)}",
            threadId = threadId,
            accountId = account.id,
            remoteMessageId = remoteId,
            senderName = account.displayName,
            senderEmail = account.emailAddress,
            recipientEmails = cleanTo,
            subject = cleanSubject,
            bodyPlain = finalBody,
            timestamp = now,
            isFromMe = true,
            isRead = true
        )
        dao.upsertThread(newThread)
        dao.upsertMessage(newMsg)
        onInboxChanged()
        return Result.success(newThread)
    }

    suspend fun markThreadRead(
        threadId: String,
        isRead: Boolean,
        remoteSyncScope: kotlinx.coroutines.CoroutineScope? = null
    ) {
        if (isRead) notificationManager.cancelThreadNotification(threadId)
        dao.setThreadUnread(threadId, !isRead)
        dao.setMessagesRead(threadId, isRead)
        onInboxChanged()

        val thread = dao.getThreadById(threadId) ?: return
        val account = dao.getAccountById(thread.accountId) ?: return
        val syncBlock: suspend () -> Unit = {
            runCatching {
                when (account.providerType) {
                    ProviderType.GMAIL_OAUTH -> gmailApiClient.setRead(account, thread, isRead)
                    ProviderType.IMAP_SMTP -> imapSmtpClient.setRead(account, thread, isRead)
                    ProviderType.DEMO -> Unit
                }
            }
        }
        if (remoteSyncScope != null) {
            remoteSyncScope.launch { syncBlock() }
        } else {
            syncBlock()
        }
    }

    suspend fun toggleFlag(
        threadId: String,
        remoteSyncScope: kotlinx.coroutines.CoroutineScope? = null
    ): Boolean {
        val thread = dao.getThreadById(threadId) ?: return false
        val newFlagged = !thread.isFlagged
        dao.setThreadFlagged(threadId, newFlagged)
        onInboxChanged()

        val account = dao.getAccountById(thread.accountId) ?: return newFlagged
        val syncBlock: suspend () -> Unit = {
            runCatching {
                when (account.providerType) {
                    ProviderType.GMAIL_OAUTH -> gmailApiClient.setFlagged(account, thread, newFlagged)
                    ProviderType.IMAP_SMTP -> imapSmtpClient.setFlagged(account, thread, newFlagged)
                    ProviderType.DEMO -> Unit
                }
            }
        }
        if (remoteSyncScope != null) {
            remoteSyncScope.launch { syncBlock() }
        } else {
            syncBlock()
        }
        return newFlagged
    }

    suspend fun moveToFolder(
        threadId: String,
        folder: MailFolder,
        remoteSyncScope: kotlinx.coroutines.CoroutineScope? = null
    ) {
        if (folder == MailFolder.TRASH || folder == MailFolder.ARCHIVE) {
            notificationManager.cancelThreadNotification(threadId)
        }
        val thread = dao.getThreadById(threadId) ?: return
        dao.setThreadFolder(threadId, folder)
        onInboxChanged()

        val account = dao.getAccountById(thread.accountId) ?: return
        val syncBlock: suspend () -> Unit = {
            runCatching {
                if (folder == MailFolder.TRASH) {
                    when (account.providerType) {
                        ProviderType.GMAIL_OAUTH -> gmailApiClient.moveToTrash(account, thread)
                        ProviderType.IMAP_SMTP -> imapSmtpClient.moveToTrash(account, thread)
                        ProviderType.DEMO -> Unit
                    }
                } else if (folder == MailFolder.ARCHIVE) {
                    when (account.providerType) {
                        ProviderType.GMAIL_OAUTH -> gmailApiClient.archiveThread(account, thread)
                        ProviderType.IMAP_SMTP -> imapSmtpClient.archiveThread(account, thread)
                        ProviderType.DEMO -> Unit
                    }
                }
            }
        }
        if (remoteSyncScope != null) {
            remoteSyncScope.launch { syncBlock() }
        } else {
            syncBlock()
        }
    }

    /**
     * Permanently clears all trashed conversations locally and empties Trash on connected mail servers.
     */
    suspend fun clearTrash(): Int = coroutineScope {
        val trashThreads = dao.getTrashThreads()
        trashThreads.forEach { notificationManager.cancelThreadNotification(it.id) }
        val deletedLocal = dao.deleteAllTrashThreads()

        val accounts = dao.getEnabledAccounts()
        accounts.map { account ->
            async {
                when (account.providerType) {
                    ProviderType.GMAIL_OAUTH -> gmailApiClient.emptyTrash(account)
                    ProviderType.IMAP_SMTP -> imapSmtpClient.emptyTrash(account)
                    ProviderType.DEMO -> Result.success(Unit)
                }
            }
        }.forEach { it.await() }

        onInboxChanged()
        deletedLocal
    }

    companion object {
        fun appendSignature(body: String, signature: String): String {
            val cleanBody = body.trimEnd()
            val cleanSig = signature.trim()
            if (cleanSig.isBlank()) return cleanBody
            if (cleanBody.endsWith(cleanSig)) return cleanBody
            return if (cleanBody.isBlank()) "-- \n$cleanSig" else "$cleanBody\n\n-- \n$cleanSig"
        }
    }

    suspend fun simulateIncomingPushEmail(): EmailThread? {
        val accounts = dao.getEnabledAccounts()
        val targetAccount = accounts.firstOrNull() ?: return null
        val settings = settingsRepository.getCurrentSettings()
        val now = System.currentTimeMillis()
        val threadId = "t_push_${now % 100000}"

        val body = "Testing Chicken's custom notification buttons & quick replies — pull down the notification shade to try them!"
        val thread = EmailThread(
            id = threadId,
            accountId = targetAccount.id,
            subject = "Chicken Push Notification Test",
            snippet = body.take(140),
            primarySenderName = "Chicken Mail",
            primarySenderEmail = "test@chickenmail.app",
            participantsSummary = "Chicken Mail",
            latestTimestamp = now,
            isUnread = true,
            folder = MailFolder.INBOX,
            messageCount = 1
        )
        val msg = EmailMessage(
            id = "m_push_$now",
            threadId = threadId,
            accountId = targetAccount.id,
            senderName = "Chicken Mail",
            senderEmail = "test@chickenmail.app",
            recipientEmails = targetAccount.emailAddress,
            subject = thread.subject,
            bodyPlain = body,
            timestamp = now,
            isFromMe = false,
            isRead = false
        )
        dao.upsertThread(thread)
        dao.upsertMessage(msg)

        notificationManager.showIncomingEmailNotification(
            account = targetAccount,
            thread = thread,
            message = msg,
            settings = settings
        )
        onInboxChanged()
        return thread
    }
}
