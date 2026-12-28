package com.chicken.mail.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.privacy.OpenPgpHelper
import com.chicken.mail.ui.components.AccountBadgePill
import com.chicken.mail.ui.components.TimePresetDialog
import com.chicken.mail.ui.components.UndoSendBanner
import com.chicken.mail.ui.viewmodel.MailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(
    viewModel: MailViewModel,
    onNavigateBack: () -> Unit,
    onSentOpenThread: (String) -> Unit
) {
    val context = LocalContext.current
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
        topBar = {
            TopAppBar(
                title = { Text("Compose", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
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
                        Icon(Icons.Outlined.Lock, contentDescription = "Encrypt with OpenPGP")
                    }

                    // Send Later (Schedule)
                    IconButton(
                        enabled = canSend,
                        onClick = { showScheduleDialog = true }
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ScheduleSend, contentDescription = "Schedule send")
                    }

                    // Send (honors Undo Send delay)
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
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send email",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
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
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExposedDropdownMenuBox(
                expanded = accountMenuExpanded,
                onExpandedChange = { accountMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedAccount?.let { "${it.displayName} <${it.emailAddress}>" } ?: "No account",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("From") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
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

            OutlinedTextField(
                value = toField,
                onValueChange = { toField = it },
                label = { Text("To") },
                placeholder = { Text("friend@gmail.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = subjectField,
                onValueChange = { subjectField = it },
                label = { Text("Subject") },
                placeholder = { Text("Quick catch-up") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            OutlinedTextField(
                value = bodyField,
                onValueChange = { bodyField = it },
                label = { Text("Message") },
                placeholder = { Text("Write your message like a text...") },
                minLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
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
