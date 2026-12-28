package com.chicken.mail.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.RefreshInterval
import com.chicken.mail.ui.components.ChickenLogo
import com.chicken.mail.ui.viewmodel.MailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MailViewModel,
    onRequestNotificationPermission: () -> Unit,
    onAddAccount: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()

    var showIntervalDialog by remember { mutableStateOf(false) }
    var editingQuickResponseIndex by remember { mutableStateOf<Int?>(null) }
    var showAddQuickResponseDialog by remember { mutableStateOf(false) }
    var quickResponseDraft by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chicken Settings", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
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
            // Section 1: Push Notifications & Refresh Frequency
            SettingsSectionCard(title = "Push Notifications & Refresh") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Push Notifications", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Alert immediately when new emails arrive in any unified inbox",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.pushNotificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) onRequestNotificationPermission()
                            viewModel.setPushNotificationsEnabled(enabled)
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showIntervalDialog = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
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

                FilledTonalButton(
                    onClick = {
                        onRequestNotificationPermission()
                        viewModel.sendTestPushNotification()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send Test Push Notification")
                }
            }

            // Section 2: Customizable Notification Quick Actions (Read, Flag, Delete, Reply, Archive)
            SettingsSectionCard(
                title = "Notification Quick Actions",
                subtitle = "Choose up to ${NotificationQuickAction.MAX_NOTIFICATION_ACTIONS} action buttons shown on incoming email notifications and reorder them."
            ) {
                // Live mini notification preview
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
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
                            Text(
                                action.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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

            // Section 3: Editable Quick Responses (used in Notification Direct Reply & Chat Thread)
            SettingsSectionCard(
                title = "Editable Quick Responses",
                subtitle = "Shown as one-tap reply chips inside push notifications and at the bottom of chat threads."
            ) {
                settings.quickResponses.forEachIndexed { idx, response ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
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
                        }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit response")
                        }
                        IconButton(onClick = {
                            val updated = settings.quickResponses.toMutableList().apply { removeAt(idx) }
                            viewModel.setQuickResponses(updated)
                        }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Delete response",
                                tint = MaterialTheme.colorScheme.error
                            )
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

            // Section 4: Unified Accounts
            SettingsSectionCard(
                title = "Unified Accounts (${accounts.size})",
                subtitle = "All enabled accounts merge automatically into All Inboxes."
            ) {
                accounts.forEach { account ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(account.colorHex))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(account.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${account.emailAddress} · ${account.providerType.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = account.enabled,
                            onCheckedChange = { viewModel.toggleAccountEnabled(account, it) }
                        )
                        IconButton(onClick = { viewModel.removeAccount(account.id) }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Remove account",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onAddAccount,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Email Address")
                }
            }

            // Section 5: Messaging & Material You Preferences
            SettingsSectionCard(title = "Chat Layout & Theme") {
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
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingToggleRow(
                    title = "Material You Dynamic Color",
                    subtitle = "Match wallpaper colors on Android 12+ (off = classic Gmail palette)",
                    checked = settings.dynamicMaterialYouColor,
                    onCheckedChange = viewModel::setDynamicColor
                )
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.setRefreshInterval(interval)
                                    showIntervalDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = interval == settings.refreshInterval,
                                onClick = {
                                    viewModel.setRefreshInterval(interval)
                                    showIntervalDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(interval.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    interval.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIntervalDialog = false }) { Text("Done") }
            }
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
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
