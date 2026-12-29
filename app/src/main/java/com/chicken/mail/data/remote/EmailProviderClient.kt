package com.chicken.mail.data.remote

import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread

data class MessageFlagUpdate(
    val threadId: String,
    val messageId: String,
    val isRead: Boolean,
    val isFlagged: Boolean,
    val imapUid: Long = 0L
)

data class SyncResult(
    val threads: List<EmailThread>,
    val messages: List<EmailMessage>,
    val error: String? = null,
    val flagUpdates: List<MessageFlagUpdate> = emptyList(),
    val totalServerMessages: Int = -1,
    val nextPageToken: String? = null,
    val hasMoreOnServer: Boolean = false
)

interface EmailProviderClient {
    suspend fun syncRecentMail(
        account: EmailAccount,
        maxThreads: Int = 25,
        skipMessageIds: Set<String> = emptySet(),
        offsetFromNewest: Int = 0,
        pageToken: String? = null
    ): SyncResult

    suspend fun sendReply(
        account: EmailAccount,
        thread: EmailThread,
        toAddress: String,
        body: String
    ): Result<String>

    suspend fun sendNewEmail(
        account: EmailAccount,
        toAddress: String,
        subject: String,
        body: String
    ): Result<String>

    suspend fun setRead(
        account: EmailAccount,
        thread: EmailThread,
        isRead: Boolean,
        threadMessages: List<EmailMessage> = emptyList()
    ): Result<Unit>

    suspend fun setFlagged(
        account: EmailAccount,
        thread: EmailThread,
        isFlagged: Boolean,
        threadMessages: List<EmailMessage> = emptyList()
    ): Result<Unit>

    suspend fun moveToTrash(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage> = emptyList()
    ): Result<Unit>

    suspend fun archiveThread(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage> = emptyList()
    ): Result<Unit> = Result.success(Unit)

    suspend fun emptyTrash(account: EmailAccount): Result<Unit> = Result.success(Unit)
}
