package com.chicken.mail.ui.screens

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.model.AiProvider
import com.chicken.mail.data.model.AppSettings
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.RefreshInterval
import com.chicken.mail.data.model.SwipeAction
import com.chicken.mail.data.model.UiStyle
import com.chicken.mail.data.privacy.OpenPgpHelper
import com.chicken.mail.ui.components.ChickenLogo
import com.chicken.mail.ui.theme.AppleColors
import com.chicken.mail.ui.theme.LocalUiStyle
import com.chicken.mail.ui.theme.ThunderbirdColors
import com.chicken.mail.ui.viewmodel.MailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MailViewModel,
    onRequestNotificationPermission: () -> Unit,
    onAddAccount: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val loadedCountsByAccount by viewModel.loadedCountsByAccount.collectAsStateWithLifecycle()
    val accountLoadProgress by viewModel.accountLoadProgress.collectAsStateWithLifecycle()
    val updateState by viewModel.updateUiState.collectAsStateWithLifecycle()

    var showIntervalDialog by remember { mutableStateOf(false) }
    var showSwipeRightDialog by remember { mutableStateOf(false) }
    var showSwipeLeftDialog by remember { mutableStateOf(false) }
    var showAiProviderDialog by remember { mutableStateOf(false) }
    var editingQuickResponseIndex by remember { mutableStateOf<Int?>(null) }
    var showAddQuickResponseDialog by remember { mutableStateOf(false) }
    var quickResponseDraft by remember { mutableStateOf("") }
    var editingSignatureAccount by remember { mutableStateOf<com.chicken.mail.data.model.EmailAccount?>(null) }
    var signatureDraft by remember { mutableStateOf("") }

    var aiKeyInput by remember { mutableStateOf(viewModel.getStoredAiApiKey()) }
    var aiModelInput by remember(settings.aiModelName) { mutableStateOf(settings.aiModelName) }
    var aiBaseUrlInput by remember(settings.aiCustomBaseUrl) { mutableStateOf(settings.aiCustomBaseUrl) }

    val openKeychainInstalled = remember(context) { OpenPgpHelper.isOpenKeychainInstalled(context) }
    val ignoringBatteryOpt = remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (isThunderbird) {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    title = {
                        Text(
                            text = "Settings",
                            style = if (isThunderbird) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = if (isThunderbird) FontWeight.Medium else FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            if (isThunderbird) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 0. App UI Style Switcher (iOS Mail vs. Thunderbird)
            SettingsSectionCard(
                title = "Interface Style",
                subtitle = "Switch anytime between Apple iOS Mail and Thunderbird for Android."
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UiStyle.entries.forEach { style ->
                        UiStyleChoiceCard(
                            style = style,
                            selected = settings.uiStyle == style,
                            onClick = { viewModel.setUiStyle(style) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 1. Push Notifications & Refresh Schedule
            SettingsSectionCard(title = "Push Notifications & Reliable Sync") {
                SettingToggleRow(
                    title = "Push Notifications",
                    subtitle = "Alert immediately when new emails arrive in any unified inbox",
                    checked = settings.pushNotificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) onRequestNotificationPermission()
                        viewModel.setPushNotificationsEnabled(enabled)
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showIntervalDialog = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Refresh / Push Frequency", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        Text(
                            text = "${settings.refreshInterval.label} — ${settings.refreshInterval.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = {
                            onRequestNotificationPermission()
                            viewModel.sendTestPushNotification()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Push")
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (ignoringBatteryOpt) "Battery OK" else "Battery Push")
                    }
                }
            }

            // 2. Privacy & Security
            SettingsSectionCard(
                title = "Privacy & Security",
                subtitle = "Local-first: connects directly from your phone to IMAP/SMTP with zero third-party mail cloud."
            ) {
                SettingToggleRow(
                    title = "Tracker & Spy Pixel Blocking",
                    subtitle = "Automatically strip invisible spy pixels and URL tracking parameters (utm_*, fbclid, etc.)",
                    checked = settings.stripTrackersAndPixels,
                    onCheckedChange = viewModel::setStripTrackers
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingToggleRow(
                    title = "Hide images unless approved",
                    subtitle = "Off by default (auto-view images). Turn on to hide email pictures until approved per email or sender.",
                    checked = settings.blockRemoteImages,
                    onCheckedChange = viewModel::setBlockRemoteImages
                )
                if (settings.trustedImageSenders.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${settings.trustedImageSenders.size} trusted sender(s) always load images",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = viewModel::clearTrustedImageSenders) {
                            Text("Reset")
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OpenPGP Encryption (OpenKeychain)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (openKeychainInstalled) "OpenKeychain detected — PGP decrypt & encrypt active" else "Optional: install OpenKeychain for end-to-end PGP encryption",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!openKeychainInstalled) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(OpenPgpHelper.buildInstallOpenKeychainIntent()) }
                        }) { Text("Get App") }
                    }
                }
            }

            // 3. Inbox Triage, Screener, Swipes, Undo Send
            SettingsSectionCard(title = "Inbox Triage & Productivity") {
                SettingToggleRow(
                    title = "Sender Screener / Gatekeeper",
                    subtitle = "Hold first-time senders in the Screener queue until you approve or block them",
                    checked = settings.senderScreenerEnabled,
                    onCheckedChange = viewModel::setSenderScreenerEnabled
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingToggleRow(
                    title = "Auto-Bundle Newsletters",
                    subtitle = "Automatically route emails with List-Unsubscribe headers into Newsletters & Feeds",
                    checked = settings.autoBundleNewsletters,
                    onCheckedChange = viewModel::setAutoBundleNewsletters
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showSwipeRightDialog = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Swipe, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Swipe Right Action", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(settings.swipeRightAction.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showSwipeLeftDialog = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Swipe, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Swipe Left Action", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(settings.swipeLeftAction.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text("Undo Send Delay", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppSettings.UNDO_SEND_OPTIONS.forEach { sec ->
                        FilterChip(
                            selected = settings.undoSendDelaySeconds == sec,
                            onClick = { viewModel.setUndoSendDelaySeconds(sec) },
                            label = { Text(if (sec == 0) "Off" else "${sec}s") }
                        )
                    }
                }
            }

            // 4. Smart & Optional AI Tools (Free On-Device or BYOK)
            SettingsSectionCard(
                title = "Smart & Optional AI Tools",
                subtitle = "Zero subscription. Works free on-device for summaries, bills & dates, or plug in your own API key / local Ollama server."
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAiProviderDialog = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Intelligence Engine", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(settings.aiProvider.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                if (settings.aiProvider != AiProvider.ON_DEVICE_ONLY) {
                    Spacer(Modifier.height(10.dp))
                    if (settings.aiProvider.requiresApiKey) {
                        OutlinedTextField(
                            value = aiKeyInput,
                            onValueChange = { aiKeyInput = it },
                            label = { Text("Your ${settings.aiProvider.name} API Key (encrypted)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedTextField(
                        value = aiModelInput,
                        onValueChange = { aiModelInput = it },
                        label = { Text("Model name (default: ${settings.aiProvider.defaultModel})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (settings.aiProvider == AiProvider.LOCAL_OLLAMA) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aiBaseUrlInput,
                            onValueChange = { aiBaseUrlInput = it },
                            label = { Text("Local Endpoint URL") },
                            placeholder = { Text(settings.aiProvider.defaultEndpoint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            viewModel.saveAiApiKey(aiKeyInput)
                            viewModel.setAiModelName(aiModelInput)
                            viewModel.setAiCustomBaseUrl(aiBaseUrlInput)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save AI Settings") }
                }
            }

            // 5. Notification Quick Actions (up to 3)
            SettingsSectionCard(
                title = "Notification Quick Actions",
                subtitle = "Choose up to ${NotificationQuickAction.MAX_NOTIFICATION_ACTIONS} action buttons shown on incoming email notifications and reorder them."
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChickenLogo(size = 20.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Chicken · now", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Maya Lin", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Friday ramen? 7:15 works!", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            settings.notificationActions.forEach { action ->
                                Text(
                                    text = action.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                val selectedList = settings.notificationActions
                val orderedAll = selectedList + NotificationQuickAction.entries.filterNot { it in selectedList }

                orderedAll.forEach { action ->
                    val isSelected = action in selectedList
                    val selectedIdx = selectedList.indexOf(action)
                    val canToggleOn = isSelected || selectedList.size < NotificationQuickAction.MAX_NOTIFICATION_ACTIONS

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            enabled = canToggleOn,
                            onCheckedChange = { checked ->
                                val next = if (checked) {
                                    (selectedList + action).take(NotificationQuickAction.MAX_NOTIFICATION_ACTIONS)
                                } else {
                                    (selectedList - action).ifEmpty { listOf(NotificationQuickAction.REPLY) }
                                }
                                viewModel.setNotificationActions(next)
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(action.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(action.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isSelected && selectedList.size > 1) {
                            IconButton(
                                enabled = selectedIdx > 0,
                                onClick = {
                                    val mutable = selectedList.toMutableList()
                                    val moved = mutable.removeAt(selectedIdx)
                                    mutable.add(selectedIdx - 1, moved)
                                    viewModel.setNotificationActions(mutable)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                enabled = selectedIdx < selectedList.lastIndex,
                                onClick = {
                                    val mutable = selectedList.toMutableList()
                                    val moved = mutable.removeAt(selectedIdx)
                                    mutable.add(selectedIdx + 1, moved)
                                    viewModel.setNotificationActions(mutable)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 6. Editable Quick Responses
            SettingsSectionCard(
                title = "Editable Quick Responses",
                subtitle = "Shown as one-tap reply chips inside push notifications and at the bottom of chat threads."
            ) {
                settings.quickResponses.forEachIndexed { idx, response ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = response,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                        IconButton(onClick = {
                            quickResponseDraft = response
                            editingQuickResponseIndex = idx
                        }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit response") }
                        IconButton(onClick = {
                            val updated = settings.quickResponses.toMutableList().apply { removeAt(idx) }
                            viewModel.setQuickResponses(updated)
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete response", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        quickResponseDraft = ""
                        showAddQuickResponseDialog = true
                    },
                    enabled = settings.quickResponses.size < 8,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Quick Response")
                }
            }

            // 7. Unified Accounts
            SettingsSectionCard(
                title = "Unified Accounts (${accounts.size})",
                subtitle = "All enabled accounts merge into All Inboxes. Load older mail or set a signature per account."
            ) {
                accounts.forEachIndexed { idx, account ->
                    val loadedCount = loadedCountsByAccount[account.id] ?: 0
                    val isThisLoading = accountLoadProgress?.accountId == account.id
                    val anyAccountLoading = accountLoadProgress != null

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(Color(account.colorHex)))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(account.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${account.emailAddress} · $loadedCount loaded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (account.signature.isNotBlank()) {
                                    Text(
                                        text = "Signature: ${account.signature.replace("\n", " ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                }
                            }
                            Switch(checked = account.enabled, onCheckedChange = { viewModel.toggleAccountEnabled(account, it) })
                            IconButton(onClick = { viewModel.removeAccount(account.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove account", tint = MaterialTheme.colorScheme.error)
                            }
                        }

                        if (isThisLoading) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = if (accountLoadProgress?.isLoadAll == true) {
                                        "Loading all emails… +${accountLoadProgress?.loadedSoFar ?: 0} added"
                                    } else {
                                        "Loading up to 500 emails… +${accountLoadProgress?.loadedSoFar ?: 0} added"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.cancelAccountEmailLoad() }) {
                                    Text("Stop")
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        editingSignatureAccount = account
                                        signatureDraft = account.signature
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1.1f)
                                ) {
                                    Text(
                                        text = if (account.signature.isBlank()) "Signature" else "Edit Sig",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                FilledTonalButton(
                                    enabled = !anyAccountLoading,
                                    onClick = { viewModel.loadEmailsForAccount(account.id, 500) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Load 500", style = MaterialTheme.typography.labelMedium)
                                }
                                FilledTonalButton(
                                    enabled = !anyAccountLoading,
                                    onClick = { viewModel.loadEmailsForAccount(account.id, null) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Load All", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    if (idx < accounts.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onAddAccount, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Email Address")
                }
            }

            // 8. Appearance & Chat Layout (including True AMOLED Black)
            SettingsSectionCard(title = "Chat Layout & Material 3 Theme") {
                SettingToggleRow(
                    title = "True AMOLED Black Dark Mode",
                    subtitle = "Pitch-black (#000000) surfaces for OLED screens in dark mode",
                    checked = settings.amoledBlackDarkTheme,
                    onCheckedChange = viewModel::setAmoledBlack
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingToggleRow(
                    title = "Material You Dynamic Color",
                    subtitle = "Match wallpaper colors on Android 12+ (applies in Thunderbird UI style)",
                    checked = settings.dynamicMaterialYouColor,
                    onCheckedChange = viewModel::setDynamicColor
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingToggleRow(
                    title = "Show quick reply chips in chat",
                    subtitle = "Display editable quick replies above the text reply box",
                    checked = settings.showQuickRepliesInChat,
                    onCheckedChange = viewModel::setShowQuickRepliesInChat
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingToggleRow(
                    title = "Collapse quoted reply chains",
                    subtitle = "Hide 'On Mon... wrote:' blocks so emails read like SMS",
                    checked = settings.collapseQuotedText,
                    onCheckedChange = viewModel::setCollapseQuotedText
                )
            }

            // 9. About Chicken Mail — Sophia Tribute
            SettingsSectionCard(title = "About Chicken Mail") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChickenLogo(size = 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Made in loving memory of Sophia (– Late 2026), the absolute nicest Silkie hen. Pour out some scratch grains for a real one. Bawk in peace.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 10. App Updates (GitHub Releases in `github` flavor; F-Droid managed in `foss` flavor)
            if (com.chicken.mail.BuildConfig.ENABLE_SELF_UPDATER) {
                SettingsSectionCard(
                    title = "App Updates (GitHub)",
                    subtitle = "Current version: Chicken v${com.chicken.mail.BuildConfig.VERSION_NAME} · tehred5pade/chicken-mail"
                ) {
                    SettingToggleRow(
                        title = "Auto-check GitHub for new releases",
                        subtitle = "Automatically check on startup and daily in the background",
                        checked = settings.autoCheckUpdates,
                        onCheckedChange = viewModel::setAutoCheckUpdates
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        enabled = !updateState.isChecking && !updateState.isDownloading,
                        onClick = { viewModel.openUpdateDialog() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                updateState.isChecking -> "Checking GitHub releases…"
                                updateState.availableRelease != null -> "Update Available: ${updateState.availableRelease!!.tagName} — Install"
                                else -> "Check for Updates Now"
                            }
                        )
                    }
                    if (!updateState.statusMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = updateState.statusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                SettingsSectionCard(
                    title = "App Version & License",
                    subtitle = "Chicken v${com.chicken.mail.BuildConfig.VERSION_NAME} (FOSS Build) · GPL-3.0-or-later"
                ) {
                    Text(
                        text = "This open-source build contains zero proprietary Google Play Services and receives updates through F-Droid.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showIntervalDialog) {
        AlertDialog(
            onDismissRequest = { showIntervalDialog = false },
            title = { Text("Refresh & Push Frequency") },
            text = {
                Column {
                    RefreshInterval.entries.forEach { interval ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.setRefreshInterval(interval)
                                    showIntervalDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = interval == settings.refreshInterval, onClick = {
                                viewModel.setRefreshInterval(interval)
                                showIntervalDialog = false
                            })
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(interval.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(interval.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showIntervalDialog = false }) { Text("Done") } }
        )
    }

    if (showSwipeRightDialog || showSwipeLeftDialog) {
        val isRight = showSwipeRightDialog
        val current = if (isRight) settings.swipeRightAction else settings.swipeLeftAction
        AlertDialog(
            onDismissRequest = {
                showSwipeRightDialog = false
                showSwipeLeftDialog = false
            },
            title = { Text(if (isRight) "Swipe Right Action" else "Swipe Left Action") },
            text = {
                Column {
                    SwipeAction.entries.forEach { action ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (isRight) viewModel.setSwipeRightAction(action) else viewModel.setSwipeLeftAction(action)
                                    showSwipeRightDialog = false
                                    showSwipeLeftDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = action == current, onClick = {
                                if (isRight) viewModel.setSwipeRightAction(action) else viewModel.setSwipeLeftAction(action)
                                showSwipeRightDialog = false
                                showSwipeLeftDialog = false
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(action.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSwipeRightDialog = false
                    showSwipeLeftDialog = false
                }) { Text("Close") }
            }
        )
    }

    if (showAiProviderDialog) {
        AlertDialog(
            onDismissRequest = { showAiProviderDialog = false },
            title = { Text("Choose Intelligence Engine") },
            text = {
                Column {
                    AiProvider.entries.forEach { provider ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.setAiProvider(provider)
                                    showAiProviderDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = provider == settings.aiProvider, onClick = {
                                viewModel.setAiProvider(provider)
                                showAiProviderDialog = false
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(provider.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAiProviderDialog = false }) { Text("Close") } }
        )
    }

    if (showAddQuickResponseDialog || editingQuickResponseIndex != null) {
        val isEditing = editingQuickResponseIndex != null
        AlertDialog(
            onDismissRequest = {
                showAddQuickResponseDialog = false
                editingQuickResponseIndex = null
            },
            title = { Text(if (isEditing) "Edit Quick Response" else "New Quick Response") },
            text = {
                OutlinedTextField(
                    value = quickResponseDraft,
                    onValueChange = { quickResponseDraft = it },
                    label = { Text("Quick reply message") },
                    placeholder = { Text("e.g. On my way!") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = quickResponseDraft.isNotBlank(),
                    onClick = {
                        val updated = settings.quickResponses.toMutableList()
                        val idx = editingQuickResponseIndex
                        if (idx != null && idx in updated.indices) {
                            updated[idx] = quickResponseDraft.trim()
                        } else {
                            updated.add(quickResponseDraft.trim())
                        }
                        viewModel.setQuickResponses(updated)
                        showAddQuickResponseDialog = false
                        editingQuickResponseIndex = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                    TextButton(onClick = {
                        showAddQuickResponseDialog = false
                        editingQuickResponseIndex = null
                    }) { Text("Cancel") }
                }
            )
        }

        val sigAccount = editingSignatureAccount
        if (sigAccount != null) {
            AlertDialog(
                onDismissRequest = { editingSignatureAccount = null },
                title = { Text("Email Signature", fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Appended automatically to every email and reply sent from ${sigAccount.emailAddress}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = signatureDraft,
                            onValueChange = { signatureDraft = it },
                            label = { Text("Signature") },
                            placeholder = { Text("e.g. Sent from Chicken Mail") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.updateAccountSignature(sigAccount.id, signatureDraft)
                            editingSignatureAccount = null
                        }
                    ) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        if (sigAccount.signature.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    viewModel.updateAccountSignature(sigAccount.id, "")
                                    editingSignatureAccount = null
                                }
                            ) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                        }
                        TextButton(onClick = { editingSignatureAccount = null }) { Text("Cancel") }
                    }
                }
        )
    }
}

@Composable
private fun UiStyleChoiceCard(
    style: UiStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when (style) {
        UiStyle.IOS_MAIL -> AppleColors.SystemBlueLight
        UiStyle.THUNDERBIRD -> ThunderbirdColors.BlueLight
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Miniature live layout preview
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
            ) {
                if (style == UiStyle.IOS_MAIL) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(accent)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(9.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Thunderbird top app bar strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(16.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(1.dp))
                                            .background(MaterialTheme.colorScheme.onSurfaceVariant)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(28.dp)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurfaceVariant)
                                )
                            }
                            // Color-striped Thunderbird mail rows
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(accent, Color(0xFFD93025), Color(0xFF188038)).forEach { stripe ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(10.dp)
                                                .background(stripe)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(stripe.copy(alpha = 0.7f))
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.55f)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                                        )
                                    }
                                }
                            }
                        }
                        // Thunderbird floating compose FAB
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .width(20.dp)
                                .height(11.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(accent)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = style.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = if (style == UiStyle.IOS_MAIL) "Apple Mail look" else "Classic Android UI",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isThunderbird) title else title.uppercase(),
            style = if (isThunderbird) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
            fontWeight = if (isThunderbird) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isThunderbird) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(if (isThunderbird) 16.dp else 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                content()
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isThunderbird) {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        } else {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AppleColors.SystemGreenLight,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }
}
