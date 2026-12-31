package com.chicken.mail.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.model.UiStyle
import com.chicken.mail.data.privacy.OpenPgpHelper
import com.chicken.mail.ui.components.AccountBadgePill
import com.chicken.mail.ui.components.TimePresetDialog
import com.chicken.mail.ui.components.UndoSendBanner
import com.chicken.mail.ui.theme.LocalUiStyle
import com.chicken.mail.ui.viewmodel.MailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(
    viewModel: MailViewModel,
    onNavigateBack: () -> Unit,
    onSentOpenThread: (String) -> Unit
) {
    val context = LocalContext.current
    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val pendingUndo by viewModel.pendingUndoSend.collectAsStateWithLifecycle()
    val enabledAccounts = remember(accounts) { accounts.filter { it.enabled } }

    var selectedAccountId by remember(enabledAccounts) {
        mutableStateOf(enabledAccounts.firstOrNull()?.id.orEmpty())
    }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var toField by remember { mutableStateOf("") }
    var subjectField by remember { mutableStateOf("") }
    var bodyField by remember { mutableStateOf("") }
    var showScheduleDialog by remember { mutableStateOf(false) }

    val selectedAccount = enabledAccounts.firstOrNull { it.id == selectedAccountId }
        ?: enabledAccounts.firstOrNull()
    val canSend = selectedAccount != null && toField.isNotBlank() && bodyField.isNotBlank()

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
                    navigationIcon = {
                        if (isThunderbird) {
                            IconButton(onClick = onNavigateBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else {
                            TextButton(onClick = onNavigateBack) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = if (isThunderbird) "Compose" else "New Message",
                            style = if (isThunderbird) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = if (isThunderbird) FontWeight.Medium else FontWeight.SemiBold
                        )
                    },
                    actions = {
                        // OpenPGP / OpenKeychain encrypt action
                        IconButton(
                            enabled = bodyField.isNotBlank(),
                            onClick = {
                                if (OpenPgpHelper.isOpenKeychainInstalled(context)) {
                                    runCatching {
                                        context.startActivity(
                                            OpenPgpHelper.buildEncryptIntent(bodyField, toField.trim())
                                        )
                                    }
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Install OpenKeychain for OpenPGP encryption",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    runCatching { context.startActivity(OpenPgpHelper.buildInstallOpenKeychainIntent()) }
                                }
                            }
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = "Encrypt with OpenPGP",
                                tint = if (bodyField.isNotBlank()) {
                                    if (isThunderbird) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Send Later (Schedule)
                        IconButton(
                            enabled = canSend,
                            onClick = { showScheduleDialog = true }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ScheduleSend,
                                contentDescription = "Schedule send",
                                tint = if (canSend) {
                                    if (isThunderbird) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (isThunderbird) {
                            IconButton(
                                enabled = canSend,
                                onClick = {
                                    val acct = selectedAccount ?: return@IconButton
                                    viewModel.composeAndSend(
                                        accountId = acct.id,
                                        to = toField,
                                        subject = subjectField,
                                        body = bodyField,
                                        onSuccess = onSentOpenThread
                                    )
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send email",
                                    tint = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            // Apple Mail circular blue upward-arrow Send button
                            FilledIconButton(
                                enabled = canSend,
                                onClick = {
                                    val acct = selectedAccount ?: return@FilledIconButton
                                    viewModel.composeAndSend(
                                        accountId = acct.id,
                                        to = toField,
                                        subject = subjectField,
                                        body = bodyField,
                                        onSuccess = onSentOpenThread
                                    )
                                },
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .size(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowUpward,
                                    contentDescription = "Send email",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            }
        },
        bottomBar = {
            UndoSendBanner(
                pending = pendingUndo,
                onUndo = viewModel::cancelPendingUndoSend
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            // Inline Apple Mail "To:" field
            AppleComposeRow(label = "To:") {
                BasicTextField(
                    value = toField,
                    onValueChange = { toField = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = 16.dp)
            )

            // Inline Apple Mail "From:" picker
            Box {
                AppleComposeRow(
                    label = "From:",
                    modifier = Modifier.clickable { accountMenuExpanded = true }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selectedAccount?.emailAddress ?: "No account",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = "Choose account",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = accountMenuExpanded,
                    onDismissRequest = { accountMenuExpanded = false }
                ) {
                    enabledAccounts.forEach { account ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AccountBadgePill(account.displayName, account.colorHex)
                                    Text(account.emailAddress, style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            onClick = {
                                selectedAccountId = account.id
                                accountMenuExpanded = false
                            }
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = 16.dp)
            )

            // Inline Apple Mail "Subject:" field
            AppleComposeRow(label = "Subject:") {
                BasicTextField(
                    value = subjectField,
                    onValueChange = { subjectField = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = 16.dp)
            )

            // Clean borderless Apple Mail body canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 280.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (bodyField.isEmpty()) {
                    Text(
                        text = "Write your message...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = bodyField,
                    onValueChange = { bodyField = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 260.dp)
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showScheduleDialog && selectedAccount != null) {
        TimePresetDialog(
            title = "Schedule Send",
            onDismiss = { showScheduleDialog = false },
            onSelect = { preset ->
                showScheduleDialog = false
                viewModel.scheduleCompose(
                    accountId = selectedAccount.id,
                    to = toField,
                    subject = subjectField,
                    body = bodyField,
                    sendAtEpochMs = preset.targetEpochMs,
                    label = preset.label,
                    onScheduled = onNavigateBack
                )
            }
        )
    }
}

@Composable
private fun AppleComposeRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}
