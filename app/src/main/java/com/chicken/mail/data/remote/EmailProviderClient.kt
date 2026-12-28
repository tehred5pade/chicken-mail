package com.chicken.mail.data.remote

import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread

data class SyncResult(
    val threads: List<EmailThread>,
    val messages: List<EmailMessage>,
    val error: String? = null
)

interface EmailProviderClient {
    suspend fun syncRecentMail(account: EmailAccount, maxThreads: Int = 25): SyncResult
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

    suspend fun setRead(account: EmailAccount, thread: EmailThread, isRead: Boolean): Result<Unit>
    suspend fun setFlagged(account: EmailAccount, thread: EmailThread, isFlagged: Boolean): Result<Unit>
    suspend fun moveToTrash(account: EmailAccount, thread: EmailThread): Result<Unit>
}
