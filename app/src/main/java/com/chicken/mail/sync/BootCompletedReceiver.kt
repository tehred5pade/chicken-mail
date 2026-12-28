package com.chicken.mail.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chicken.mail.ChickenApp
import com.chicken.mail.data.model.ProviderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? ChickenApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.settingsRepository.getCurrentSettings()
                val hasImap = app.database.emailDao().getEnabledAccounts()
                    .any { it.providerType == ProviderType.IMAP_SMTP }
                app.syncScheduler.applySchedule(settings, hasLiveImapAccounts = hasImap)
            } finally {
                pending.finish()
            }
        }
    }
}
