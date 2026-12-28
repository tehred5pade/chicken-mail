package com.chicken.mail.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MailFolder {
    INBOX,
    SENT,
    ARCHIVE,
    TRASH,
    SNOOZED,
    NEWSLETTERS,
    SCREENER
}

@Entity(
    tableName = "email_threads",
    foreignKeys = [
        ForeignKey(
            entity = EmailAccount::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("accountId"),
        Index("latestTimestamp"),
        Index("folder")
    ]
)
data class EmailThread(
    @PrimaryKey val id: String,
    val accountId: String,
    val remoteThreadId: String = "",
    val subject: String,
    val snippet: String,
    val primarySenderName: String,
    val primarySenderEmail: String,
    val participantsSummary: String,
    val latestTimestamp: Long,
    val isUnread: Boolean = true,
    val isFlagged: Boolean = false,
    val folder: MailFolder = MailFolder.INBOX,
    val messageCount: Int = 1,
    val hasAttachments: Boolean = false,
    val snoozedUntilEpochMs: Long = 0L,
    val unsubscribeUrl: String = "",
    val unsubscribeMailto: String = "",
    val unsubscribeOneClick: Boolean = false,
    val isNewsletter: Boolean = false,
    val trackersBlockedCount: Int = 0,
    val hasPgpEncryption: Boolean = false
)

/**
 * Joined projection used in the unified inbox list so every row knows its source account
 * name and color indicator without extra lookups.
 */
data class ThreadWithAccount(
    val thread: EmailThread,
    val accountEmail: String,
    val accountDisplayName: String,
    val accountColorHex: Long
)
