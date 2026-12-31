package com.chicken.mail.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Apple iOS Mail style email thread renderer:
 * - Collapses older messages in multi-email threads by default behind a crisp `+N` pill on the
 *   latest email's header row (and resets to collapsed every time the email is closed & reopened).
 * - Clicking `+N` expands all past messages and turns the toggle into a `−` button to collapse all.
 * - Renders original sanitized HTML inside a sandboxed, JS-disabled WebView.
 * - Opens clicked links externally via Chrome Custom Tabs.
 */
@Composable
fun OriginalEmailThreadView(
    threadId: String,
    thread: EmailThread?,
    accountEmail: String,
    accountColorHex: Long,
    messages: List<EmailMessage>,
    allowRemoteImages: Boolean,
    isActivePage: Boolean = true,
    onOpenExternalUrl: (String) -> Unit,
    onDecryptPgp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Always default to collapsed whenever this email is opened (or swiped away and returned to)
    var olderExpanded by remember(threadId) { mutableStateOf(false) }
    LaunchedEffect(isActivePage) {
        if (!isActivePage) olderExpanded = false
    }

    val olderMessages = remember(messages) {
        if (messages.size > 1) messages.dropLast(1) else emptyList()
    }
    val latestMessage = messages.lastOrNull()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (olderExpanded && olderMessages.isNotEmpty()) {
            item(key = "older_collapse_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${olderMessages.size} earlier ${if (olderMessages.size == 1) "message" else "messages"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CollapseCountPill(
                        expanded = true,
                        collapsedCount = olderMessages.size,
                        onClick = { olderExpanded = false }
                    )
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }

            items(olderMessages, key = { msg -> "orig_old_${msg.id}" }) { msg ->
                OriginalEmailMessageItem(
                    message = msg,
                    accountColorHex = accountColorHex,
                    initiallyExpanded = false,
                    collapsedOlderCount = 0,
                    olderExpanded = false,
                    onToggleOlderExpanded = null,
                    allowRemoteImages = allowRemoteImages,
                    onOpenExternalUrl = onOpenExternalUrl,
                    onDecryptPgp = onDecryptPgp
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(start = 68.dp)
                )
            }
        }

        if (latestMessage != null) {
            item(key = "orig_latest_${latestMessage.id}") {
                OriginalEmailMessageItem(
                    message = latestMessage,
                    accountColorHex = accountColorHex,
                    initiallyExpanded = true,
                    collapsedOlderCount = olderMessages.size,
                    olderExpanded = olderExpanded,
                    onToggleOlderExpanded = if (olderMessages.isNotEmpty()) {
                        { olderExpanded = !olderExpanded }
                    } else null,
                    allowRemoteImages = allowRemoteImages,
                    onOpenExternalUrl = onOpenExternalUrl,
                    onDecryptPgp = onDecryptPgp
                )
            }
        }
    }
}

@Composable
private fun CollapseCountPill(
    expanded: Boolean,
    collapsedCount: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.Remove else Icons.Rounded.Add,
                contentDescription = if (expanded) "Collapse earlier emails" else "Expand $collapsedCount earlier emails",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            if (!expanded) {
                Text(
                    text = "$collapsedCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun OriginalEmailMessageItem(
    message: EmailMessage,
    accountColorHex: Long,
    initiallyExpanded: Boolean,
    collapsedOlderCount: Int,
    olderExpanded: Boolean,
    onToggleOlderExpanded: (() -> Unit)?,
    allowRemoteImages: Boolean,
    onOpenExternalUrl: (String) -> Unit,
    onDecryptPgp: (String) -> Unit
) {
    var expanded by remember(message.id) { mutableStateOf(initiallyExpanded) }
    var showFullHeaders by remember(message.id) { mutableStateOf(false) }
    val fullDate = remember(message.timestamp) {
        SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.getDefault()).format(Date(message.timestamp))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Apple Mail style message header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SenderAvatar(
                name = message.senderName,
                size = 38.dp,
                accountDotColor = Color(accountColorHex)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRelativeTimestamp(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (expanded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showFullHeaders = !showFullHeaders }
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = if (message.recipientEmails.isNotBlank()) {
                                "To: ${message.recipientEmails.substringBefore(",").substringBefore("@")}"
                            } else "To: Me",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (showFullHeaders) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = "Show email headers",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Text(
                        text = message.bodyPlain.replace("\n", " "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onToggleOlderExpanded != null && collapsedOlderCount > 0) {
                Spacer(Modifier.width(10.dp))
                CollapseCountPill(
                    expanded = olderExpanded,
                    collapsedCount = collapsedOlderCount,
                    onClick = onToggleOlderExpanded
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(visible = showFullHeaders) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "From: ${message.senderName} <${message.senderEmail}>",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (message.recipientEmails.isNotBlank()) {
                                Text(
                                    text = "To: ${message.recipientEmails}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Date: $fullDate",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (message.isPgpEncrypted || message.isPgpSigned) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clickable { onDecryptPgp(message.bodyPlain) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (message.isPgpEncrypted) "PGP Encrypted · Tap to decrypt via OpenKeychain" else "PGP Signed · Tap to verify",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (message.bodyHtml.isNotBlank()) {
                    OriginalHtmlWebView(
                        htmlBody = message.bodyHtml,
                        allowRemoteImages = allowRemoteImages,
                        onOpenExternalUrl = onOpenExternalUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                } else {
                    // Clean Gmail-style plain-text fallback (for plain-text emails or pre-v0.3.3 cached messages)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (message.bodyPlain.isNotBlank()) {
                            Text(
                                text = message.bodyPlain,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        val imageUrls = remember(message.remoteImageUrls) {
                            message.remoteImageUrls.lines().filter { it.isNotBlank() }
                        }
                        if (imageUrls.isNotEmpty() && allowRemoteImages) {
                            imageUrls.take(12).forEach { imgUrl ->
                                InlineRemoteImage(
                                    url = imgUrl,
                                    onClick = {
                                        if (imgUrl.startsWith("https://", true) || imgUrl.startsWith("http://", true)) {
                                            onOpenExternalUrl(imgUrl)
                                        }
                                    }
                                )
                            }
                        }

                        if (message.bodyQuoted.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = message.bodyQuoted,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                if (message.attachmentNames.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.AttachFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = message.attachmentNames,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OriginalHtmlWebView(
    htmlBody: String,
    allowRemoteImages: Boolean,
    onOpenExternalUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val wrappedHtml = remember(htmlBody) { buildResponsiveEmailDocument(htmlBody) }
    val surfaceBg = MaterialTheme.colorScheme.surface.toArgb()

    AndroidView(
        modifier = modifier.clip(RoundedCornerShape(10.dp)),
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                // Use crisp white paper canvas for HTML emails just like Gmail so dark ink is always legible
                setBackgroundColor(AndroidColor.WHITE)
                isHorizontalScrollBarEnabled = false
                isVerticalScrollBarEnabled = false
                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    databaseEnabled = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    builtInZoomControls = false
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    loadsImagesAutomatically = allowRemoteImages
                    blockNetworkImage = !allowRemoteImages
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        if (url.startsWith("https://", true) || url.startsWith("http://", true) || url.startsWith("mailto:", true)) {
                            onOpenExternalUrl(url)
                        }
                        return true
                    }
                }
                loadDataWithBaseURL("https://chicken.local/", wrappedHtml, "text/html", "UTF-8", null)
                tag = Pair(wrappedHtml, allowRemoteImages)
            }
        },
        update = { webView ->
            val currentTag = webView.tag as? Pair<*, *>
            val newTag = Pair(wrappedHtml, allowRemoteImages)
            if (currentTag != newTag) {
                webView.settings.loadsImagesAutomatically = allowRemoteImages
                webView.settings.blockNetworkImage = !allowRemoteImages
                webView.loadDataWithBaseURL("https://chicken.local/", wrappedHtml, "text/html", "UTF-8", null)
                webView.tag = newTag
            }
            // Keep background clean
            if (surfaceBg == 0) {
                webView.setBackgroundColor(AndroidColor.WHITE)
            }
        }
    )
}

private fun buildResponsiveEmailDocument(rawSanitizedHtml: String): String {
    val trimmed = rawSanitizedHtml.trim()
    val responsiveCss = """
        <style>
            html, body {
                margin: 0;
                padding: 12px;
                background-color: #ffffff;
                color: #1f1f1f;
                font-family: -apple-system, BlinkMacSystemFont, "Roboto", "Segoe UI", sans-serif;
                font-size: 15px;
                line-height: 1.48;
                word-wrap: break-word;
                overflow-wrap: break-word;
                max-width: 100%;
                box-sizing: border-box;
            }
            img {
                max-width: 100% !important;
                height: auto !important;
            }
            table {
                max-width: 100% !important;
                box-sizing: border-box;
            }
            pre, code {
                white-space: pre-wrap;
                word-break: break-word;
            }
            a {
                color: #1a73e8;
            }
        </style>
    """.trimIndent()

    val viewportMeta = """<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=3.0" />"""

    return if (trimmed.contains("<html", ignoreCase = true)) {
        if (trimmed.contains("</head>", ignoreCase = true)) {
            trimmed.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$viewportMeta\n$responsiveCss\n</head>")
        } else {
            "$viewportMeta\n$responsiveCss\n$trimmed"
        }
    } else {
        """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8" />
            $viewportMeta
            $responsiveCss
        </head>
        <body>
            $trimmed
        </body>
        </html>
        """.trimIndent()
    }
}
