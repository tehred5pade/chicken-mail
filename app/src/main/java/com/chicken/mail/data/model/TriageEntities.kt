package com.chicken.mail.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ScreenerDecision {
    PENDING,
    APPROVED,
    NEWSLETTER,
    BLOCKED
}

@Entity(tableName = "screened_senders")
data class ScreenedSender(
    @PrimaryKey val senderEmail: String,
    val senderName: String,
    val decision: ScreenerDecision,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

enum class ScheduledSendStatus {
    PENDING,
    SENT,
    CANCELED
}

@Entity(tableName = "scheduled_messages")
data class ScheduledMessage(
    @PrimaryKey val id: String,
    val accountId: String,
    val threadId: String? = null,
    val toAddress: String,
    val subject: String,
    val body: String,
    val scheduledEpochMs: Long,
    val status: ScheduledSendStatus = ScheduledSendStatus.PENDING
)

enum class PendingSyncActionType {
    SET_READ,
    SET_FLAGGED,
    MOVE_TRASH,
    ARCHIVE
}

@Entity(tableName = "pending_sync_actions")
data class PendingSyncAction(
    @PrimaryKey val id: String,
    val accountId: String,
    val threadId: String,
    val actionType: PendingSyncActionType,
    val boolValue: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "notified_messages")
data class NotifiedMessage(
    @PrimaryKey val messageId: String,
    val notifiedAtEpochMs: Long = System.currentTimeMillis()
)
