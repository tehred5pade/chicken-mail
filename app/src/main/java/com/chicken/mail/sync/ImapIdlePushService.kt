package com.chicken.mail.sync

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.chicken.mail.ChickenApp
import com.chicken.mail.R
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.ProviderType
import com.chicken.mail.notifications.ChickenNotificationManager
import com.sun.mail.imap.IMAPFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Properties
import javax.mail.Folder
import javax.mail.Session
import javax.mail.event.MessageCountAdapter
import javax.mail.event.MessageCountEvent

/**
 * Maintains real-time IMAP IDLE (RFC 2177) push connections for all enabled IMAP accounts
 * with a 10-minute NOOP keep-alive heartbeat and automatic reconnect on Wi-Fi/cellular switches.
 */
class ImapIdlePushService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val accountJobs = mutableListOf<Job>()
    private var networkCallbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val app = applicationContext as? ChickenApp ?: return
            scope.launch {
                // Sync anything that arrived while offline, then ensure IDLE sockets are fresh
                runCatching { app.mailRepository.syncAllAccounts(notifyNewMail = true) }
                restartListeners()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerNetworkMonitor()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, ChickenNotificationManager.CHANNEL_PUSH_SERVICE)
            .setSmallIcon(R.drawable.ic_chicken_notification)
            .setContentTitle("Chicken Push Active")
            .setContentText("Listening for instant incoming mail")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()

        startForeground(FOREGROUND_ID, notification)
        restartListeners()
        return START_STICKY
    }

    private fun registerNetworkMonitor() {
        if (networkCallbackRegistered) return
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun restartListeners() {
        synchronized(accountJobs) {
            accountJobs.forEach { it.cancel() }
            accountJobs.clear()
        }

        val app = applicationContext as? ChickenApp ?: return
        scope.launch {
            val accounts = app.database.emailDao().getEnabledAccounts()
                .filter { it.providerType == ProviderType.IMAP_SMTP && it.imapHost.isNotBlank() }

            if (accounts.isEmpty()) {
                stopSelf()
                return@launch
            }

            synchronized(accountJobs) {
                accounts.forEach { account ->
                    accountJobs += launch { listenImapIdle(app, account) }
                }
            }
        }
    }

    private suspend fun listenImapIdle(app: ChickenApp, account: EmailAccount) {
        val password = app.credentialStore.getPassword(account.id) ?: return
        var retryDelayMs = 5_000L

        while (scope.isActive) {
            var noopJob: Job? = null
            try {
                val proto = if (account.useSsl) "imaps" else "imap"
                val props = Properties().apply {
                    put("mail.store.protocol", proto)
                    put("mail.$proto.host", account.imapHost)
                    put("mail.$proto.port", account.imapPort.toString())
                    put("mail.$proto.connectiontimeout", "15000")
                    put("mail.$proto.timeout", "720000") // 12 min socket read timeout
                    if (!account.useSsl) put("mail.imap.starttls.enable", "true")
                }
                val session = Session.getInstance(props)
                val store = session.getStore(proto)
                store.connect(account.imapHost, account.imapPort, account.emailAddress, password)

                val inbox = store.getFolder("INBOX") as? IMAPFolder
                if (inbox == null) {
                    store.close()
                    return
                }
                inbox.open(Folder.READ_ONLY)
                retryDelayMs = 5_000L

                inbox.addMessageCountListener(object : MessageCountAdapter() {
                    override fun messagesAdded(ev: MessageCountEvent?) {
                        scope.launch {
                            app.mailRepository.syncAllAccounts(notifyNewMail = true)
                        }
                    }
                })

                // 10-minute NOOP heartbeat breaks IDLE cleanly before Gmail/NAT timeouts drop the socket
                noopJob = scope.launch {
                    while (isActive && inbox.isOpen && store.isConnected) {
                        delay(KEEP_ALIVE_INTERVAL_MS)
                        runCatching {
                            if (inbox.isOpen) inbox.doCommand { protocol -> protocol.simpleCommand("NOOP", null); null }
                        }
                    }
                }

                while (scope.isActive && inbox.isOpen && store.isConnected) {
                    inbox.idle(true)
                }

                noopJob.cancel()
                runCatching { inbox.close(false) }
                runCatching { store.close() }
            } catch (_: Exception) {
                noopJob?.cancel()
                delay(retryDelayMs)
                retryDelayMs = (retryDelayMs * 2).coerceAtMost(60_000L)
            }
        }
    }

    override fun onDestroy() {
        if (networkCallbackRegistered) {
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(networkCallback)
            }
            networkCallbackRegistered = false
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_REFRESH_LISTENERS = "com.chicken.mail.ACTION_REFRESH_LISTENERS"
        private const val FOREGROUND_ID = 9001
        private const val KEEP_ALIVE_INTERVAL_MS = 10 * 60 * 1000L
    }
}
