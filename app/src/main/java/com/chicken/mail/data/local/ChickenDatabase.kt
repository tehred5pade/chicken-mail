package com.chicken.mail.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.ProviderType

class ChickenConverters {
    @TypeConverter
    fun fromProviderType(value: ProviderType): String = value.name

    @TypeConverter
    fun toProviderType(value: String): ProviderType =
        ProviderType.entries.firstOrNull { it.name == value } ?: ProviderType.DEMO

    @TypeConverter
    fun fromMailFolder(value: MailFolder): String = value.name

    @TypeConverter
    fun toMailFolder(value: String): MailFolder =
        MailFolder.entries.firstOrNull { it.name == value } ?: MailFolder.INBOX
}

@Database(
    entities = [EmailAccount::class, EmailThread::class, EmailMessage::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(ChickenConverters::class)
abstract class ChickenDatabase : RoomDatabase() {
    abstract fun emailDao(): EmailDao

    companion object {
        @Volatile
        private var INSTANCE: ChickenDatabase? = null

        fun getInstance(context: Context): ChickenDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChickenDatabase::class.java,
                    "chicken_mail.db"
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
