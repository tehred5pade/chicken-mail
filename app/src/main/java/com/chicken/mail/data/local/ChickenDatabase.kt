package com.chicken.mail.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.NotifiedMessage
import com.chicken.mail.data.model.PendingSyncAction
import com.chicken.mail.data.model.PendingSyncActionType
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.data.model.ScheduledMessage
import com.chicken.mail.data.model.ScheduledSendStatus
import com.chicken.mail.data.model.ScreenedSender
import com.chicken.mail.data.model.ScreenerDecision

class ChickenConverters {
    @TypeConverter
    fun fromProviderType(value: ProviderType): String = value.name

    @TypeConverter
    fun toProviderType(value: String): ProviderType =
        ProviderType.entries.firstOrNull { it.name == value } ?: ProviderType.IMAP_SMTP

    @TypeConverter
    fun fromMailFolder(value: MailFolder): String = value.name

    @TypeConverter
    fun toMailFolder(value: String): MailFolder =
        MailFolder.entries.firstOrNull { it.name == value } ?: MailFolder.INBOX

    @TypeConverter
    fun fromScreenerDecision(value: ScreenerDecision): String = value.name

    @TypeConverter
    fun toScreenerDecision(value: String): ScreenerDecision =
        ScreenerDecision.entries.firstOrNull { it.name == value } ?: ScreenerDecision.PENDING

    @TypeConverter
    fun fromScheduledSendStatus(value: ScheduledSendStatus): String = value.name

    @TypeConverter
    fun toScheduledSendStatus(value: String): ScheduledSendStatus =
        ScheduledSendStatus.entries.firstOrNull { it.name == value } ?: ScheduledSendStatus.PENDING

    @TypeConverter
    fun fromPendingSyncActionType(value: PendingSyncActionType): String = value.name

    @TypeConverter
    fun toPendingSyncActionType(value: String): PendingSyncActionType =
        PendingSyncActionType.entries.firstOrNull { it.name == value } ?: PendingSyncActionType.SET_READ
}

@Database(
    entities = [
        EmailAccount::class,
        EmailThread::class,
        EmailMessage::class,
        ScreenedSender::class,
        ScheduledMessage::class,
        PendingSyncAction::class,
        NotifiedMessage::class
    ],
    version = 5,
    exportSchema = false
)
@TypeConverters(ChickenConverters::class)
abstract class ChickenDatabase : RoomDatabase() {
    abstract fun emailDao(): EmailDao

    companion object {
        @Volatile
        private var INSTANCE: ChickenDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE email_threads ADD COLUMN snoozedUntilEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE email_threads ADD COLUMN unsubscribeUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE email_threads ADD COLUMN unsubscribeMailto TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE email_threads ADD COLUMN unsubscribeOneClick INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE email_threads ADD COLUMN isNewsletter INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE email_threads ADD COLUMN trackersBlockedCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE email_threads ADD COLUMN hasPgpEncryption INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE email_messages ADD COLUMN remoteImageUrls TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE email_messages ADD COLUMN trackersBlockedCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE email_messages ADD COLUMN isPgpEncrypted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE email_messages ADD COLUMN isPgpSigned INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS screened_senders (
                        senderEmail TEXT NOT NULL PRIMARY KEY,
                        senderName TEXT NOT NULL,
                        decision TEXT NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS scheduled_messages (
                        id TEXT NOT NULL PRIMARY KEY,
                        accountId TEXT NOT NULL,
                        threadId TEXT,
                        toAddress TEXT NOT NULL,
                        subject TEXT NOT NULL,
                        body TEXT NOT NULL,
                        scheduledEpochMs INTEGER NOT NULL,
                        status TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE email_messages ADD COLUMN bodyHtml TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE email_accounts ADD COLUMN signature TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE email_messages ADD COLUMN imapUid INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_sync_actions (
                        id TEXT NOT NULL PRIMARY KEY,
                        accountId TEXT NOT NULL,
                        threadId TEXT NOT NULL,
                        actionType TEXT NOT NULL,
                        boolValue INTEGER NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notified_messages (
                        messageId TEXT NOT NULL PRIMARY KEY,
                        notifiedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ChickenDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChickenDatabase::class.java,
                    "chicken_mail.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
