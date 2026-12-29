package com.chicken.mail.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.NotifiedMessage
import com.chicken.mail.data.model.PendingSyncAction
import com.chicken.mail.data.model.ScheduledMessage
import com.chicken.mail.data.model.ScheduledSendStatus
import com.chicken.mail.data.model.ScreenedSender
import com.chicken.mail.data.model.ScreenerDecision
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

data class AccountMessageCount(
    val accountId: String,
    val count: Int
)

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

    @Upsert
    suspend fun upsertAccount(account: EmailAccount)

    @Update
    suspend fun updateAccount(account: EmailAccount)

    @Query("UPDATE email_accounts SET signature = :signature WHERE id = :accountId")
    suspend fun updateAccountSignature(accountId: String, signature: String)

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
        WHERE a.enabled = 1 AND t.folder = 'INBOX'
        ORDER BY t.latestTimestamp DESC
        LIMIT :limit
        """
    )
    suspend fun getUnifiedInboxSnapshot(limit: Int = 20): List<ThreadWithAccountTuple>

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
               OR a.emailAddress LIKE '%' || :query || '%'
               OR EXISTS (
                   SELECT 1 FROM email_messages m
                   WHERE m.threadId = t.id AND m.bodyPlain LIKE '%' || :query || '%'
               ))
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

    @Query("SELECT COUNT(*) FROM email_threads WHERE folder = 'SCREENER'")
    fun observeScreenerCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_threads WHERE folder = 'SNOOZED'")
    fun observeSnoozedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_threads WHERE folder = 'NEWSLETTERS'")
    fun observeNewsletterCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_messages")
    fun observeTotalLoadedMessageCount(): Flow<Int>

    @Query("SELECT accountId, COUNT(*) AS count FROM email_messages GROUP BY accountId")
    fun observeLoadedCountsByAccount(): Flow<List<AccountMessageCount>>

    @Query("SELECT COUNT(*) FROM email_messages WHERE accountId = :accountId")
    suspend fun getLoadedMessageCountForAccount(accountId: String): Int

    @Upsert
    suspend fun upsertThread(thread: EmailThread)

    @Upsert
    suspend fun upsertThreads(threads: List<EmailThread>)

    @Query("UPDATE email_threads SET isUnread = :isUnread WHERE id = :threadId")
    suspend fun setThreadUnread(threadId: String, isUnread: Boolean)

    @Query("UPDATE email_threads SET isFlagged = :isFlagged WHERE id = :threadId")
    suspend fun setThreadFlagged(threadId: String, isFlagged: Boolean)

    @Query("UPDATE email_threads SET isUnread = :isUnread, isFlagged = :isFlagged WHERE id = :threadId")
    suspend fun updateThreadFlags(threadId: String, isUnread: Boolean, isFlagged: Boolean)

    @Query("UPDATE email_threads SET messageCount = :messageCount WHERE id = :threadId")
    suspend fun setThreadMessageCount(threadId: String, messageCount: Int)

    @Query("UPDATE email_threads SET folder = :folder, snoozedUntilEpochMs = 0 WHERE id = :threadId")
    suspend fun setThreadFolder(threadId: String, folder: MailFolder)

    @Query("UPDATE email_threads SET folder = 'SNOOZED', snoozedUntilEpochMs = :untilEpochMs WHERE id = :threadId")
    suspend fun snoozeThread(threadId: String, untilEpochMs: Long)

    @Query("SELECT * FROM email_threads WHERE folder = 'SNOOZED' AND snoozedUntilEpochMs > 0 AND snoozedUntilEpochMs <= :nowEpochMs")
    suspend fun getDueSnoozedThreads(nowEpochMs: Long): List<EmailThread>

    @Query("UPDATE email_threads SET folder = :folder WHERE LOWER(primarySenderEmail) = LOWER(:senderEmail) AND folder = 'SCREENER'")
    suspend fun moveScreenedThreadsBySender(senderEmail: String, folder: MailFolder)

    @Query("DELETE FROM email_threads WHERE id = :threadId")
    suspend fun permanentlyDeleteThread(threadId: String)

    @Query("SELECT * FROM email_threads WHERE folder = 'TRASH'")
    suspend fun getTrashThreads(): List<EmailThread>

    @Query("DELETE FROM email_threads WHERE folder = 'TRASH'")
    suspend fun deleteAllTrashThreads(): Int

    // --- Messages inside a Chat Thread ---
    @Query("SELECT * FROM email_messages WHERE threadId = :threadId ORDER BY timestamp ASC")
    fun observeMessagesForThread(threadId: String): Flow<List<EmailMessage>>

    @Query("SELECT * FROM email_messages WHERE threadId = :threadId ORDER BY timestamp ASC")
    suspend fun getMessagesForThread(threadId: String): List<EmailMessage>

    @Query("SELECT COUNT(*) FROM email_messages WHERE threadId = :threadId")
    suspend fun getMessageCountForThread(threadId: String): Int

    @Query("SELECT id FROM email_messages WHERE accountId = :accountId")
    suspend fun getExistingMessageIds(accountId: String): List<String>

    @Query("SELECT id FROM email_messages WHERE accountId = :accountId AND (bodyHtml != '' OR bodyPlain != '' OR remoteImageUrls != '' OR attachmentNames != '')")
    suspend fun getCachedMessageIds(accountId: String): List<String>

    @Upsert
    suspend fun upsertMessage(message: EmailMessage)

    @Upsert
    suspend fun upsertMessages(messages: List<EmailMessage>)

    @Query("UPDATE email_messages SET isRead = :isRead WHERE threadId = :threadId")
    suspend fun setMessagesRead(threadId: String, isRead: Boolean)

    @Query("UPDATE email_messages SET isRead = :isRead WHERE id = :messageId")
    suspend fun setSingleMessageRead(messageId: String, isRead: Boolean)

    @Query("UPDATE email_messages SET isRead = :isRead, imapUid = CASE WHEN :imapUid > 0 THEN :imapUid ELSE imapUid END WHERE id = :messageId")
    suspend fun updateMessageReadAndUid(messageId: String, isRead: Boolean, imapUid: Long)

    // --- Sender Screener ---
    @Query("SELECT * FROM screened_senders ORDER BY updatedAtEpochMs DESC")
    fun observeScreenedSenders(): Flow<List<ScreenedSender>>

    @Query("SELECT * FROM screened_senders WHERE LOWER(senderEmail) = LOWER(:email) LIMIT 1")
    suspend fun getScreenedSender(email: String): ScreenedSender?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScreenedSender(sender: ScreenedSender)

    @Query("UPDATE screened_senders SET decision = :decision, updatedAtEpochMs = :now WHERE LOWER(senderEmail) = LOWER(:email)")
    suspend fun updateSenderDecision(email: String, decision: ScreenerDecision, now: Long)

    // --- Scheduled Send (Send Later) ---
    @Query("SELECT * FROM scheduled_messages WHERE status = 'PENDING' ORDER BY scheduledEpochMs ASC")
    fun observePendingScheduledMessages(): Flow<List<ScheduledMessage>>

    @Query("SELECT * FROM scheduled_messages WHERE status = 'PENDING' AND scheduledEpochMs <= :nowEpochMs")
    suspend fun getDueScheduledMessages(nowEpochMs: Long): List<ScheduledMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScheduledMessage(message: ScheduledMessage)

    @Query("UPDATE scheduled_messages SET status = :status WHERE id = :id")
    suspend fun updateScheduledMessageStatus(id: String, status: ScheduledSendStatus)

    // --- Pending Outbound Server Sync Actions ---
    @Upsert
    suspend fun upsertPendingSyncAction(action: PendingSyncAction)

    @Query("SELECT * FROM pending_sync_actions WHERE accountId = :accountId ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingSyncActionsForAccount(accountId: String): List<PendingSyncAction>

    @Query("DELETE FROM pending_sync_actions WHERE id = :id")
    suspend fun deletePendingSyncAction(id: String)

    @Query("DELETE FROM pending_sync_actions WHERE threadId = :threadId AND actionType IN ('MOVE_TRASH', 'ARCHIVE')")
    suspend fun deletePendingFolderActionsForThread(threadId: String)

    @Query("DELETE FROM pending_sync_actions WHERE accountId = :accountId")
    suspend fun deletePendingSyncActionsForAccount(accountId: String)

    // --- Notification Deduplication ---
    @Query("SELECT messageId FROM notified_messages")
    suspend fun getNotifiedMessageIds(): List<String>

    @Upsert
    suspend fun upsertNotifiedMessages(items: List<NotifiedMessage>)

    @Query("DELETE FROM notified_messages WHERE notifiedAtEpochMs < :cutoffEpochMs")
    suspend fun pruneOldNotifiedMessages(cutoffEpochMs: Long)
}
