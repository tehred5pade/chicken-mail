package com.chicken.mail.data.repository

import com.chicken.mail.data.local.CredentialStore
import com.chicken.mail.data.local.EmailDao
import com.chicken.mail.data.local.SettingsRepository
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.data.model.ThreadWithAccount
import com.chicken.mail.data.remote.GmailApiClient
import com.chicken.mail.data.remote.ImapSmtpClient
import com.chicken.mail.notifications.ChickenNotificationManager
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
    private val notificationManager: ChickenNotificationManager
) {
    fun observeAccounts(): Flow<List<EmailAccount>> = dao.observeAccounts()

    fun observeTotalUnreadCount(): Flow<Int> = dao.observeTotalUnreadCount()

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

    suspend fun purgeDemoAccounts() {
        dao.deleteDemoAccounts()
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
        if (!refreshToken.isNullOrBlank()) {
            credentialStore.saveRefreshToken(account.id, refreshToken)
        }
        if (!oauthClientId.isNullOrBlank()) {
            credentialStore.saveOAuthClientId(account.id, oauthClientId)
        }
        dao.upsertAccount(account)
        return account
    }

    suspend fun removeAccount(accountId: String) {
        credentialStore.clearAccount(accountId)
        dao.deleteAccount(accountId)
    }

    suspend fun toggleAccountEnabled(account: EmailAccount, enabled: Boolean) {
        dao.updateAccount(account.copy(enabled = enabled))
    }

    suspend fun toggleAccountNotifications(account: EmailAccount, enabled: Boolean) {
        dao.updateAccount(account.copy(notificationsEnabled = enabled))
    }

    suspend fun syncAllAccounts(notifyNewMail: Boolean = true): SyncSummary {
        val accounts = dao.getEnabledAccounts()
        val settings = settingsRepository.getCurrentSettings()
        var totalNew = 0
        val errors = mutableListOf<String>()

        for (account in accounts) {
            val client = when (account.providerType) {
                ProviderType.GMAIL_OAUTH -> gmailApiClient
                ProviderType.IMAP_SMTP -> imapSmtpClient
                ProviderType.DEMO -> {
                    dao.updateLastSync(account.id, System.currentTimeMillis())
                    continue
                }
            }

            val existingIds = dao.getExistingMessageIds(account.id).toSet()
            val result = client.syncRecentMail(account)
            if (result.error != null) {
                errors += "${account.emailAddress}: ${result.error}"
                continue
            }

            if (result.threads.isNotEmpty()) dao.upsertThreads(result.threads)
            if (result.messages.isNotEmpty()) dao.upsertMessages(result.messages)
            dao.updateLastSync(account.id, System.currentTimeMillis())

            val brandNewIncoming = result.messages.filter { msg ->
                msg.id !in existingIds && !msg.isFromMe && !msg.isRead
            }
            totalNew += brandNewIncoming.size

            if (notifyNewMail && settings.pushNotificationsEnabled && account.notificationsEnabled) {
                for (msg in brandNewIncoming.take(5)) {
                    val thread = result.threads.firstOrNull { it.id == msg.threadId } ?: continue
                    notificationManager.showIncomingEmailNotification(
                        account = account,
                        thread = thread,
                        message = msg,
                        settings = settings
                    )
                }
            }
        }
        return SyncSummary(totalNew, errors)
    }

    suspend fun sendReply(threadId: String, bodyText: String): Result<EmailMessage> {
        val cleanBody = bodyText.trim()
        if (cleanBody.isEmpty()) return Result.failure(IllegalArgumentException("Reply cannot be empty"))

        val thread = dao.getThreadById(threadId)
            ?: return Result.failure(IllegalStateException("Thread not found"))
        val account = dao.getAccountById(thread.accountId)
            ?: return Result.failure(IllegalStateException("Account not found"))

        val toAddress = thread.primarySenderEmail
        val remoteSendId = when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.sendReply(account, thread, toAddress, cleanBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.IMAP_SMTP -> imapSmtpClient.sendReply(account, thread, toAddress, cleanBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.DEMO -> "demo_sent_${System.currentTimeMillis()}"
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
            bodyPlain = cleanBody,
            timestamp = now,
            isFromMe = true,
            isRead = true
        )

        dao.upsertMessage(outgoing)
        dao.upsertThread(
            thread.copy(
                snippet = "You: $cleanBody".take(140),
                latestTimestamp = now,
                isUnread = false,
                messageCount = thread.messageCount + 1
            )
        )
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
        val cleanBody = body.trim()

        val remoteId = when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.sendNewEmail(account, cleanTo, cleanSubject, cleanBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.IMAP_SMTP -> imapSmtpClient.sendNewEmail(account, cleanTo, cleanSubject, cleanBody)
                .getOrElse { return Result.failure(it) }
            ProviderType.DEMO -> "demo_new_${System.currentTimeMillis()}"
        }

        val now = System.currentTimeMillis()
        val threadId = "t_${UUID.randomUUID().toString().take(10)}"
        val recipientName = cleanTo.substringBefore("@").replaceFirstChar { it.uppercase() }
        val newThread = EmailThread(
            id = threadId,
            accountId = account.id,
            remoteThreadId = remoteId,
            subject = cleanSubject,
            snippet = "You: $cleanBody".take(140),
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
            bodyPlain = cleanBody,
            timestamp = now,
            isFromMe = true,
            isRead = true
        )
        dao.upsertThread(newThread)
        dao.upsertMessage(newMsg)
        return Result.success(newThread)
    }

    suspend fun markThreadRead(threadId: String, isRead: Boolean) {
        dao.setThreadUnread(threadId, !isRead)
        dao.setMessagesRead(threadId, isRead)
        val thread = dao.getThreadById(threadId) ?: return
        val account = dao.getAccountById(thread.accountId) ?: return
        when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.setRead(account, thread, isRead)
            ProviderType.IMAP_SMTP -> imapSmtpClient.setRead(account, thread, isRead)
            ProviderType.DEMO -> Unit
        }
        if (isRead) notificationManager.cancelThreadNotification(threadId)
    }

    suspend fun toggleFlag(threadId: String): Boolean {
        val thread = dao.getThreadById(threadId) ?: return false
        val newFlagged = !thread.isFlagged
        dao.setThreadFlagged(threadId, newFlagged)
        val account = dao.getAccountById(thread.accountId) ?: return newFlagged
        when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.setFlagged(account, thread, newFlagged)
            ProviderType.IMAP_SMTP -> imapSmtpClient.setFlagged(account, thread, newFlagged)
            ProviderType.DEMO -> Unit
        }
        return newFlagged
    }

    suspend fun setFlag(threadId: String, flagged: Boolean) {
        val thread = dao.getThreadById(threadId) ?: return
        dao.setThreadFlagged(threadId, flagged)
        val account = dao.getAccountById(thread.accountId) ?: return
        when (account.providerType) {
            ProviderType.GMAIL_OAUTH -> gmailApiClient.setFlagged(account, thread, flagged)
            ProviderType.IMAP_SMTP -> imapSmtpClient.setFlagged(account, thread, flagged)
            ProviderType.DEMO -> Unit
        }
    }

    suspend fun moveToFolder(threadId: String, folder: MailFolder) {
        val thread = dao.getThreadById(threadId) ?: return
        dao.setThreadFolder(threadId, folder)
        if (folder == MailFolder.TRASH) {
            val account = dao.getAccountById(thread.accountId)
            when (account?.providerType) {
                ProviderType.GMAIL_OAUTH -> gmailApiClient.moveToTrash(account, thread)
                ProviderType.IMAP_SMTP -> imapSmtpClient.moveToTrash(account, thread)
                else -> Unit
            }
            notificationManager.cancelThreadNotification(threadId)
        } else if (folder == MailFolder.ARCHIVE) {
            notificationManager.cancelThreadNotification(threadId)
        }
    }

    /**
     * Simulates an incoming push email into the unified inbox and immediately fires a real
     * Android notification with the user's configured quick actions & quick reply chips.
     */
    suspend fun simulateIncomingPushEmail(): EmailThread? {
        val accounts = dao.getEnabledAccounts()
        val targetAccount = accounts.firstOrNull() ?: return null
        val settings = settingsRepository.getCurrentSettings()
        val now = System.currentTimeMillis()
        val threadId = "t_push_${now % 100000}"

        val sampleSenders = listOf(
            Triple("Maya Lin", "maya.lin@gmail.com", "Quick question about tonight"),
            Triple("Jordan Patel", "jordan@silkiestudio.io", "Build passed — ready to ship?"),
            Triple("Samira Okafor", "samira@silkiestudio.io", "Coffee before standup?")
        )
        val (senderName, senderEmail, subject) = sampleSenders[(now % sampleSenders.size).toInt()]
        val body = "Hey! Just pinging you from $senderName — try using your custom notification quick actions or replying straight from the shade!"

        val thread = EmailThread(
            id = threadId,
            accountId = targetAccount.id,
            subject = subject,
            snippet = body.take(140),
            primarySenderName = senderName,
            primarySenderEmail = senderEmail,
            participantsSummary = senderName,
            latestTimestamp = now,
            isUnread = true,
            folder = MailFolder.INBOX,
            messageCount = 1
        )
        val msg = EmailMessage(
            id = "m_push_$now",
            threadId = threadId,
            accountId = targetAccount.id,
            senderName = senderName,
            senderEmail = senderEmail,
            recipientEmails = targetAccount.emailAddress,
            subject = subject,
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
        return thread
    }
}
