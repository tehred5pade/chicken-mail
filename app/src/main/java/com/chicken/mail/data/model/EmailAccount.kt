package com.chicken.mail.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProviderType {
    GMAIL_OAUTH,
    IMAP_SMTP,
    DEMO
}

@Entity(tableName = "email_accounts")
data class EmailAccount(
    @PrimaryKey val id: String,
    val displayName: String,
    val emailAddress: String,
    val providerType: ProviderType,
    val colorHex: Long,
    val imapHost: String = "",
    val imapPort: Int = 993,
    val smtpHost: String = "",
    val smtpPort: Int = 465,
    val useSsl: Boolean = true,
    val enabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val lastSyncEpochMs: Long = 0L,
    val signature: String = ""
)

data class ProviderPreset(
    val name: String,
    val domainHint: String,
    val imapHost: String,
    val imapPort: Int,
    val smtpHost: String,
    val smtpPort: Int,
    val useSsl: Boolean = true,
    val helpNote: String = ""
)

object EmailProviderPresets {
    val all = listOf(
        ProviderPreset(
            name = "Gmail (App Password)",
            domainHint = "you@gmail.com",
            imapHost = "imap.gmail.com",
            imapPort = 993,
            smtpHost = "smtp.gmail.com",
            smtpPort = 465,
            helpNote = "Use a 16-character Google App Password (recommended when OAuth isn't configured)."
        ),
        ProviderPreset(
            name = "Outlook / Hotmail",
            domainHint = "you@outlook.com",
            imapHost = "outlook.office365.com",
            imapPort = 993,
            smtpHost = "smtp.office365.com",
            smtpPort = 587,
            useSsl = false,
            helpNote = "Uses STARTTLS on port 587 for outgoing mail."
        ),
        ProviderPreset(
            name = "Yahoo Mail",
            domainHint = "you@yahoo.com",
            imapHost = "imap.mail.yahoo.com",
            imapPort = 993,
            smtpHost = "smtp.mail.yahoo.com",
            smtpPort = 465,
            helpNote = "Generate a Yahoo App Password in Account Security."
        ),
        ProviderPreset(
            name = "iCloud Mail",
            domainHint = "you@icloud.com",
            imapHost = "imap.mail.me.com",
            imapPort = 993,
            smtpHost = "smtp.mail.me.com",
            smtpPort = 587,
            useSsl = false,
            helpNote = "Use an Apple App-Specific Password from appleid.apple.com."
        ),
        ProviderPreset(
            name = "Fastmail",
            domainHint = "you@fastmail.com",
            imapHost = "imap.fastmail.com",
            imapPort = 993,
            smtpHost = "smtp.fastmail.com",
            smtpPort = 465,
            helpNote = "Use an IMAP/SMTP app password from Fastmail Settings."
        ),
        ProviderPreset(
            name = "Custom IMAP / SMTP",
            domainHint = "you@yourdomain.com",
            imapHost = "",
            imapPort = 993,
            smtpHost = "",
            smtpPort = 465,
            helpNote = "Enter your provider's IMAP and SMTP server details."
        )
    )
}
