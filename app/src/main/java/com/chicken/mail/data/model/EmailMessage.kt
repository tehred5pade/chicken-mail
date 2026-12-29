package com.chicken.mail.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "email_messages",
    foreignKeys = [
        ForeignKey(
            entity = EmailThread::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("threadId"),
        Index("timestamp")
    ]
)
data class EmailMessage(
    @PrimaryKey val id: String,
    val threadId: String,
    val accountId: String,
    val remoteMessageId: String = "",
    val senderName: String,
    val senderEmail: String,
    val recipientEmails: String,
    val subject: String,
    /** Cleaned conversational text rendered in the text-message bubble. */
    val bodyPlain: String,
    /** Preserved quoted reply history or signature, expandable on demand. */
    val bodyQuoted: String = "",
    /** Original sanitized HTML body for viewing the email in normal Gmail-style mode. */
    val bodyHtml: String = "",
    val timestamp: Long,
    val isFromMe: Boolean = false,
    val isRead: Boolean = false,
    val attachmentNames: String = "",
    /** Newline-separated remote image URLs blocked by default until user taps "Load images". */
    val remoteImageUrls: String = "",
    val trackersBlockedCount: Int = 0,
    val isPgpEncrypted: Boolean = false,
    val isPgpSigned: Boolean = false,
    /** Permanent per-folder IMAP UID (0 for Gmail API or legacy rows before v0.4.4). */
    val imapUid: Long = 0L
)
