package com.chicken.mail.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.ThreadWithAccount
import kotlinx.coroutines.flow.Flow

data class ThreadWithAccountTuple(
    @Embedded val thread: EmailThread,
    val accountEmail: String,
    val accountDisplayName: String,
    val accountColorHex: Long
) {
    fun toModel() = ThreadWithAccount(
        thread = thread,
        accountEmail = accountEmail,
        accountDisplayName = accountDisplayName,
        accountColorHex = accountColorHex
    )
}

@Dao
interface EmailDao {

    // --- Accounts ---
    @Query("SELECT * FROM email_accounts ORDER BY id ASC")
    fun observeAccounts(): Flow<List<EmailAccount>>

    @Query("SELECT * FROM email_accounts WHERE enabled = 1")
    suspend fun getEnabledAccounts(): List<EmailAccount>

    @Query("SELECT * FROM email_accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: String): EmailAccount?

    @Query("SELECT COUNT(*) FROM email_accounts")
    suspend fun getAccountCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: EmailAccount)

    @Update
    suspend fun updateAccount(account: EmailAccount)

    @Query("DELETE FROM email_accounts WHERE id = :accountId")
    suspend fun deleteAccount(accountId: String)

    @Query("DELETE FROM email_accounts WHERE providerType = 'DEMO'")
    suspend fun deleteDemoAccounts()

    @Query("UPDATE email_accounts SET lastSyncEpochMs = :timestamp WHERE id = :accountId")
    suspend fun updateLastSync(accountId: String, timestamp: Long)

    // --- Unified & Account Threads ---
    @Query(
        """
        SELECT t.*, a.emailAddress AS accountEmail, a.displayName AS accountDisplayName, a.colorHex AS accountColorHex
        FROM email_threads t
        INNER JOIN email_accounts a ON t.accountId = a.id
        WHERE a.enabled = 1 AND t.folder = :folder
        ORDER BY t.latestTimestamp DESC
        """
    )
    fun observeUnifiedThreadsByFolder(folder: MailFolder): Flow<List<ThreadWithAccountTuple>>

    @Query(
        """
        SELECT t.*, a.emailAddress AS accountEmail, a.displayName AS accountDisplayName, a.colorHex AS accountColorHex
        FROM email_threads t
        INNER JOIN email_accounts a ON t.accountId = a.id
        WHERE a.enabled = 1 AND t.isFlagged = 1 AND t.folder != 'TRASH'
        ORDER BY t.latestTimestamp DESC
        """
    )
    fun observeUnifiedFlaggedThreads(): Flow<List<ThreadWithAccountTuple>>

    @Query(
        """
        SELECT t.*, a.emailAddress AS accountEmail, a.displayName AS accountDisplayName, a.colorHex AS accountColorHex
        FROM email_threads t
        INNER JOIN email_accounts a ON t.accountId = a.id
        WHERE t.accountId = :accountId AND t.folder = :folder
        ORDER BY t.latestTimestamp DESC
        """
    )
    fun observeAccountThreadsByFolder(
        accountId: String,
        folder: MailFolder
    ): Flow<List<ThreadWithAccountTuple>>

    @Query(
        """
        SELECT t.*, a.emailAddress AS accountEmail, a.displayName AS accountDisplayName, a.colorHex AS accountColorHex
        FROM email_threads t
        INNER JOIN email_accounts a ON t.accountId = a.id
        WHERE a.enabled = 1 AND t.folder != 'TRASH'
          AND (t.subject LIKE '%' || :query || '%'
               OR t.snippet LIKE '%' || :query || '%'
               OR t.primarySenderName LIKE '%' || :query || '%'
               OR t.primarySenderEmail LIKE '%' || :query || '%'
               OR a.emailAddress LIKE '%' || :query || '%')
        ORDER BY t.latestTimestamp DESC
        """
    )
    fun searchUnifiedThreads(query: String): Flow<List<ThreadWithAccountTuple>>

    @Query(
        """
        SELECT t.*, a.emailAddress AS accountEmail, a.displayName AS accountDisplayName, a.colorHex AS accountColorHex
        FROM email_threads t
        INNER JOIN email_accounts a ON t.accountId = a.id
        WHERE t.id = :threadId
        LIMIT 1
        """
    )
    fun observeThreadWithAccount(threadId: String): Flow<ThreadWithAccountTuple?>

    @Query("SELECT * FROM email_threads WHERE id = :threadId LIMIT 1")
    suspend fun getThreadById(threadId: String): EmailThread?

    @Query("SELECT COUNT(*) FROM email_threads WHERE isUnread = 1 AND folder = 'INBOX'")
    fun observeTotalUnreadCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_threads WHERE accountId = :accountId AND isUnread = 1 AND folder = 'INBOX'")
    fun observeAccountUnreadCount(accountId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(thread: EmailThread)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThreads(threads: List<EmailThread>)

    @Query("UPDATE email_threads SET isUnread = :isUnread WHERE id = :threadId")
    suspend fun setThreadUnread(threadId: String, isUnread: Boolean)

    @Query("UPDATE email_threads SET isFlagged = :isFlagged WHERE id = :threadId")
    suspend fun setThreadFlagged(threadId: String, isFlagged: Boolean)

    @Query("UPDATE email_threads SET folder = :folder WHERE id = :threadId")
    suspend fun setThreadFolder(threadId: String, folder: MailFolder)

    @Query("DELETE FROM email_threads WHERE id = :threadId")
    suspend fun permanentlyDeleteThread(threadId: String)

    // --- Messages inside a Chat Thread ---
    @Query("SELECT * FROM email_messages WHERE threadId = :threadId ORDER BY timestamp ASC")
    fun observeMessagesForThread(threadId: String): Flow<List<EmailMessage>>

    @Query("SELECT * FROM email_messages WHERE threadId = :threadId ORDER BY timestamp ASC")
    suspend fun getMessagesForThread(threadId: String): List<EmailMessage>

    @Query("SELECT id FROM email_messages WHERE accountId = :accountId")
    suspend fun getExistingMessageIds(accountId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: EmailMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<EmailMessage>)

    @Query("UPDATE email_messages SET isRead = :isRead WHERE threadId = :threadId")
    suspend fun setMessagesRead(threadId: String, isRead: Boolean)
}
