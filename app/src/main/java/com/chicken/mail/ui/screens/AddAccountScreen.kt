package com.chicken.mail.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.chicken.mail.BuildConfig
import com.chicken.mail.GoogleAuthUiState
import com.chicken.mail.data.model.EmailProviderPresets
import com.chicken.mail.data.remote.GoogleOAuthHelper
import com.chicken.mail.ui.components.AccountColorOptions
import com.chicken.mail.ui.viewmodel.MailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountScreen(
    viewModel: MailViewModel,
    googleAuthState: GoogleAuthUiState,
    onLaunchGoogleSignIn: () -> Unit,
    onDismissGoogleSetupError: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val liveSha1 = remember(context) { GoogleOAuthHelper.getSigningCertSha1(context) }

    var selectedPresetIndex by remember { mutableIntStateOf(0) }
    val preset = EmailProviderPresets.all[selectedPresetIndex]

    var displayName by remember { mutableStateOf("") }
    var emailAddress by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var imapHost by remember { mutableStateOf(preset.imapHost) }
    var imapPort by remember { mutableStateOf(preset.imapPort.toString()) }
    var smtpHost by remember { mutableStateOf(preset.smtpHost) }
    var smtpPort by remember { mutableStateOf(preset.smtpPort.toString()) }
    var useSsl by remember { mutableStateOf(preset.useSsl) }
    var selectedColor by remember { mutableLongStateOf(AccountColorOptions[0]) }

    var isTesting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    fun applyPreset(index: Int) {
        val item = EmailProviderPresets.all[index]
        selectedPresetIndex = index
        imapHost = item.imapHost
        imapPort = item.imapPort.toString()
        smtpHost = item.smtpHost
        smtpPort = item.smtpPort.toString()
        useSsl = item.useSsl
    }

    fun openExternalUrl(url: String) {
        val uri = Uri.parse(url)
        runCatching {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
        }.onFailure {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add Email Account", fontWeight = FontWeight.SemiBold) },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Optional Google OAuth button (shown automatically when a Client ID is baked into the build)
            if (BuildConfig.GMAIL_OAUTH_CLIENT_ID.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Sign in with Google",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Connect Gmail with OAuth 2.0 to unify multiple Gmail inboxes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            enabled = !googleAuthState.isAuthorizing,
                            onClick = onLaunchGoogleSignIn,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (googleAuthState.isAuthorizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Authorizing with Google...")
                            } else {
                                Text("Continue with Google")
                            }
                        }
                    }
                }
            }

            // Primary Thunderbird-style IMAP / SMTP + Instant Push (IMAP IDLE) setup
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Connect Email (IMAP + Push)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Instant push highlight chip
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Supports instant push notifications via IMAP IDLE — no third-party server required.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    // Provider preset selector chips
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EmailProviderPresets.all.forEachIndexed { idx, item ->
                            FilterChip(
                                selected = idx == selectedPresetIndex,
                                onClick = {
                                    applyPreset(idx)
                                    errorText = null
                                },
                                label = { Text(item.name) }
                            )
                        }
                    }

                    // One-tap Google App Password helper when Gmail preset is active
                    if (selectedPresetIndex == 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Using Gmail? Create a 16-letter App Password",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "Requires 2-Step Verification on your Google account. Paste it with or without spaces — Chicken strips spaces automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { openExternalUrl("https://myaccount.google.com/apppasswords") },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Open Google App Passwords")
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else if (preset.helpNote.isNotBlank()) {
                        Text(
                            text = preset.helpNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Account nickname (optional)") },
                        placeholder = { Text("e.g. Personal Gmail, Work") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = emailAddress,
                        onValueChange = { next ->
                            emailAddress = next
                            // Auto-detect common email providers as the user types
                            val lower = next.lowercase()
                            when {
                                lower.endsWith("@gmail.com") || lower.endsWith("@googlemail.com") -> applyPreset(0)
                                lower.endsWith("@outlook.com") || lower.endsWith("@hotmail.com") || lower.endsWith("@live.com") -> applyPreset(1)
                                lower.endsWith("@yahoo.com") -> applyPreset(2)
                                lower.endsWith("@icloud.com") || lower.endsWith("@me.com") -> applyPreset(3)
                                lower.endsWith("@fastmail.com") -> applyPreset(4)
                            }
                        },
                        label = { Text("Email address") },
                        placeholder = { Text(preset.domainHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (selectedPresetIndex == 0) "Google App Password (16 chars)" else "Password / App Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = imapHost,
                            onValueChange = { imapHost = it },
                            label = { Text("IMAP host") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = imapPort,
                            onValueChange = { imapPort = it },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = smtpHost,
                            onValueChange = { smtpHost = it },
                            label = { Text("SMTP host") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = smtpPort,
                            onValueChange = { smtpPort = it },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Use SSL/TLS (recommended)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useSsl, onCheckedChange = { useSsl = it })
                    }

                    Text("Unified Inbox Badge Color", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccountColorOptions.forEach { colorHex ->
                            val isSelected = colorHex == selectedColor
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorHex))
                                    .border(
                                        width = if (isSelected) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = colorHex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (errorText != null) {
                        Text(
                            text = errorText!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        enabled = !isTesting && emailAddress.contains("@") && password.isNotBlank() && imapHost.isNotBlank(),
                        onClick = {
                            isTesting = true
                            errorText = null
                            viewModel.addImapAccount(
                                displayName = displayName,
                                email = emailAddress,
                                password = password,
                                imapHost = imapHost,
                                imapPort = imapPort.toIntOrNull() ?: 993,
                                smtpHost = smtpHost,
                                smtpPort = smtpPort.toIntOrNull() ?: 465,
                                useSsl = useSsl,
                                colorHex = selectedColor,
                                skipTest = false
                            ) { result ->
                                isTesting = false
                                if (result.isSuccess) {
                                    onNavigateBack()
                                } else {
                                    errorText = result.exceptionOrNull()?.localizedMessage
                                        ?: "Connection failed. Check email, App Password, and IMAP host."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Verifying IMAP connection...")
                        } else {
                            Text("Verify & Add to Unified Inbox")
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    val activeOAuthDetail = googleAuthState.setupErrorDetail
    if (activeOAuthDetail != null) {
        AlertDialog(
            onDismissRequest = {
                copiedLabel = null
                onDismissGoogleSetupError()
            },
            title = { Text("Google OAuth Setup Details", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = activeOAuthDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    CopyableValueRow(
                        label = "Package name",
                        value = context.packageName,
                        onCopy = {
                            clipboard.setText(AnnotatedString(context.packageName))
                            copiedLabel = "Copied package name"
                        }
                    )
                    CopyableValueRow(
                        label = "APK SHA-1 fingerprint",
                        value = liveSha1,
                        onCopy = {
                            clipboard.setText(AnnotatedString(liveSha1))
                            copiedLabel = "Copied SHA-1 fingerprint"
                        }
                    )
                    if (copiedLabel != null) {
                        Text(
                            text = copiedLabel!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        copiedLabel = null
                        onDismissGoogleSetupError()
                    }
                ) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun CopyableValueRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}
