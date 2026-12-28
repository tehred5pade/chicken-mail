package com.chicken.mail

import android.app.Application
import com.chicken.mail.data.local.ChickenDatabase
import com.chicken.mail.data.local.CredentialStore
import com.chicken.mail.data.local.SettingsRepository
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.data.remote.GmailApiClient
import com.chicken.mail.data.remote.GoogleOAuthHelper
import com.chicken.mail.data.remote.GoogleOAuthPkceClient
import com.chicken.mail.data.remote.ImapSmtpClient
import com.chicken.mail.data.repository.MailRepository
import com.chicken.mail.notifications.ChickenNotificationManager
import com.chicken.mail.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChickenApp : Application() {

    private val exceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }
    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    lateinit var database: ChickenDatabase
        private set
    lateinit var credentialStore: CredentialStore
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var notificationManager: ChickenNotificationManager
        private set
    lateinit var syncScheduler: SyncScheduler
        private set
    lateinit var oauthPkceClient: GoogleOAuthPkceClient
        private set
    lateinit var gmailApiClient: GmailApiClient
        private set
    lateinit var mailRepository: MailRepository
        private set
    lateinit var updateChecker: com.chicken.mail.update.GitHubUpdateChecker
        private set
    lateinit var apkUpdateInstaller: com.chicken.mail.update.ApkUpdateInstaller
        private set

    override fun onCreate() {
        super.onCreate()

        database = ChickenDatabase.getInstance(this)
        credentialStore = CredentialStore(this)
        settingsRepository = SettingsRepository(this)
        notificationManager = ChickenNotificationManager(this)
        syncScheduler = SyncScheduler(this)
        oauthPkceClient = GoogleOAuthPkceClient()
        updateChecker = com.chicken.mail.update.GitHubUpdateChecker()
        apkUpdateInstaller = com.chicken.mail.update.ApkUpdateInstaller(this)

        gmailApiClient = GmailApiClient(
            credentialStore = credentialStore,
            tokenRefresher = { email ->
                val accountId = "gmail_${email.lowercase().hashCode().toUInt()}"
                val refreshToken = credentialStore.getRefreshToken(accountId)
                val clientId = credentialStore.getOAuthClientId(accountId)
                    ?: BuildConfig.GMAIL_OAUTH_CLIENT_ID.takeIf { it.isNotBlank() }

                if (!refreshToken.isNullOrBlank() && !clientId.isNullOrBlank()) {
                    oauthPkceClient.refreshAccessToken(clientId, refreshToken)
                        .getOrNull()
                        ?.let { refreshed ->
                            refreshed.refreshToken?.let { credentialStore.saveRefreshToken(accountId, it) }
                            refreshed.accessToken
                        }
                } else {
                    GoogleOAuthHelper.refreshAccessTokenSilently(this, email)
                }
            }
        )
        val imapClient = ImapSmtpClient(
            credentialStore = credentialStore,
            inlineImageDir = java.io.File(filesDir, "inline_images")
        )

        mailRepository = MailRepository(
            dao = database.emailDao(),
            credentialStore = credentialStore,
            settingsRepository = settingsRepository,
            gmailApiClient = gmailApiClient,
            imapSmtpClient = imapClient,
            notificationManager = notificationManager,
            onInboxChanged = {
                com.chicken.mail.widget.ChickenInboxWidgetProvider.notifyAllWidgets(this)
            }
        )

        notificationManager.createChannels()
        syncScheduler.ensurePeriodicTriageWorker()

        appScope.launch {
            // Ensure no fake/demo accounts remain from earlier builds
            mailRepository.purgeDemoAccounts()
            val settings = settingsRepository.getCurrentSettings()
            val hasImap = database.emailDao().getEnabledAccounts()
                .any { it.providerType == ProviderType.IMAP_SMTP }
            syncScheduler.applySchedule(settings, hasLiveImapAccounts = hasImap)
            syncScheduler.scheduleDailyUpdateCheck(BuildConfig.ENABLE_SELF_UPDATER && settings.autoCheckUpdates)
        }
    }
}
