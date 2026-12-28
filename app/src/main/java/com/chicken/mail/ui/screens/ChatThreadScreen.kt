package com.chicken.mail.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Unsubscribe
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.ai.ThreadInsights
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.privacy.OpenPgpHelper
import com.chicken.mail.ui.components.AccountBadgePill
import com.chicken.mail.ui.components.InlineRemoteImage
import com.chicken.mail.ui.components.OriginalEmailThreadView
import com.chicken.mail.ui.components.SenderAvatar
import com.chicken.mail.ui.components.TimePresetDialog
import com.chicken.mail.ui.components.UndoSendBanner
import com.chicken.mail.ui.components.formatBubbleTime
import com.chicken.mail.ui.components.formatChatDateHeader
import com.chicken.mail.ui.viewmodel.MailViewModel

/**
 * Swipe-navigable thread viewer:
 * - Ordered newest-first (matching the Inbox list):
 *   - Swipe RIGHT -> next newer email (page - 1)
 *   - Swipe LEFT  -> previous older email (page + 1)
 * - Supports toggling between Chicken's SMS-style Chat View and Original Gmail-style Email View.
 */
@Composable
fun ChatThreadScreen(
    threadId: String,
    viewModel: MailViewModel,
    onNavigateBack: () -> Unit
) {
    val allThreads by viewModel.threads.collectAsStateWithLifecycle()

    // Snapshot the ordered list of thread IDs at open time so marking read doesn't shift pages mid-swipe
    val pagerThreadIds = remember(threadId) {
        val currentIds = allThreads.map { it.thread.id }
        if (threadId in currentIds) currentIds else listOf(threadId)
    }
    val initialPage = remember(threadId, pagerThreadIds) {
        pagerThreadIds.indexOf(threadId).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { pagerThreadIds.size }
    )

    // Automatically mark newly swiped-to email as read
    LaunchedEffect(pagerState.currentPage, pagerThreadIds) {
        val activeId = pagerThreadIds.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        val activeItem = allThreads.firstOrNull { it.thread.id == activeId }
        if (activeItem?.thread?.isUnread == true) {
            viewModel.markThreadRead(activeId, isRead = true)
        }
    }

    HorizontalPager(
        state = pagerState,
        key = { page -> pagerThreadIds[page] },
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val pageThreadId = pagerThreadIds[page]
        ChatThreadPage(
            threadId = pageThreadId,
            pageIndex = page,
            totalPages = pagerThreadIds.size,
            viewModel = viewModel,
            onNavigateBack = onNavigateBack
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatThreadPage(
    threadId: String,
    pageIndex: Int,
    totalPages: Int,
    viewModel: MailViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val threadFlow = remember(threadId) { viewModel.observeThread(threadId) }
    val messagesFlow = remember(threadId) { viewModel.observeMessages(threadId) }

    val threadInfo by threadFlow.collectAsStateWithLifecycle()
    val messages by messagesFlow.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pendingUndo by viewModel.pendingUndoSend.collectAsStateWithLifecycle()

    var draftReply by remember(threadId) { mutableStateOf("") }
    var showHeaderDetails by remember(threadId) { mutableStateOf(false) }
    var userOverrodeViewMode by remember(threadId) { mutableStateOf<Boolean?>(null) }
    var loadImagesForThisEmail by remember(threadId) { mutableStateOf(false) }
    var showSnoozeDialog by remember(threadId) { mutableStateOf(false) }
    var showScheduleReplyDialog by remember(threadId) { mutableStateOf(false) }

    var isAnalyzing by remember(threadId) { mutableStateOf(false) }
    var insights by remember(threadId) { mutableStateOf<ThreadInsights?>(null) }

    val listState = rememberLazyListState()

    val thread = threadInfo?.thread
    val isSuspectedBusiness = remember(thread, messages) {
        com.chicken.mail.data.privacy.SenderClassifier.isSuspectedBusiness(thread, messages)
    }
    val showOriginalEmailView = userOverrodeViewMode ?: isSuspectedBusiness
    val senderTrustedForImages = thread != null &&
        thread.primarySenderEmail.lowercase() in settings.trustedImageSenders
    val allowRemoteImages = !settings.blockRemoteImages || senderTrustedForImages || loadImagesForThisEmail

    LaunchedEffect(messages.size, showOriginalEmailView) {
        if (!showOriginalEmailView && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun openExternalUrl(url: String) {
        val uri = Uri.parse(url)
        if (url.startsWith("mailto:", ignoreCase = true)) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            return
        }
        runCatching {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
        }.onFailure {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
    }

    val totalBlockedRemoteImages = remember(messages) {
        messages.sumOf { msg ->
            msg.remoteImageUrls.lines().count { it.isNotBlank() }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showHeaderDetails = !showHeaderDetails }
                        ) {
                            SenderAvatar(
                                name = thread?.primarySenderName ?: "?",
                                size = 36.dp,
                                accountDotColor = threadInfo?.let { Color(it.accountColorHex) }
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = thread?.primarySenderName ?: "Conversation",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (threadInfo != null) {
                                    val posLabel = if (totalPages > 1) " · ${pageIndex + 1}/$totalPages" else ""
                                    Text(
                                        text = "via ${threadInfo!!.accountEmail}$posLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        if (thread != null) {
                            // Toggle Original Email View (Gmail-style) vs Chat View
                            IconButton(
                                onClick = { userOverrodeViewMode = !showOriginalEmailView }
                            ) {
                                Icon(
                                    imageVector = if (showOriginalEmailView) Icons.Outlined.Forum else Icons.Outlined.Article,
                                    contentDescription = if (showOriginalEmailView) "Switch to Chat View" else "Original Email View",
                                    tint = if (showOriginalEmailView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Summarize & Extract (On-Device Free or BYOK AI)
                            IconButton(
                                enabled = !isAnalyzing,
                                onClick = {
                                    isAnalyzing = true
                                    viewModel.analyzeThread(thread.id) { res ->
                                        isAnalyzing = false
                                        insights = res.getOrNull()
                                    }
                                }
                            ) {
                                if (isAnalyzing) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Outlined.AutoAwesome,
                                        contentDescription = "Summarize & Extract",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            IconButton(onClick = { showSnoozeDialog = true }) {
                                Icon(Icons.Outlined.Schedule, contentDescription = "Snooze")
                            }

                            IconButton(onClick = { viewModel.toggleFlag(thread.id) }) {
                                Icon(
                                    imageVector = if (thread.isFlagged) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Flag",
                                    tint = if (thread.isFlagged) Color(0xFFF4B400) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(onClick = {
                                viewModel.archiveThread(thread.id)
                                onNavigateBack()
                            }) {
                                Icon(Icons.Outlined.Archive, contentDescription = "Archive")
                            }

                            IconButton(onClick = {
                                viewModel.deleteThread(thread.id)
                                onNavigateBack()
                            }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                )

                // Compact subject + View mode + Privacy Shield + One-Tap Unsubscribe strip
                if (thread != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showHeaderDetails = !showHeaderDetails }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = thread.subject,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = if (showHeaderDetails) 3 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (showHeaderDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = "Toggle details",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // View mode + Privacy & Unsubscribe action bar
                            val hasUnsub = thread.unsubscribeUrl.isNotBlank() || thread.unsubscribeMailto.isNotBlank()
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AssistChip(
                                    onClick = { userOverrodeViewMode = !showOriginalEmailView },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (showOriginalEmailView) Icons.Outlined.Forum else Icons.Outlined.Article,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (showOriginalEmailView) "Switch to Chat view" else "Original email view",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )

                                if (thread.trackersBlockedCount > 0) {
                                    AssistChip(
                                        onClick = {},
                                        leadingIcon = {
                                            Icon(
                                                Icons.Outlined.Shield,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        label = {
                                            Text(
                                                "${thread.trackersBlockedCount} tracker(s) stripped",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    )
                                }

                                    if (totalBlockedRemoteImages > 0 && !allowRemoteImages) {
                                        AssistChip(
                                            onClick = { loadImagesForThisEmail = true },
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            label = {
                                                Text(
                                                    "Load images (this email)",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                        AssistChip(
                                            onClick = {
                                                loadImagesForThisEmail = true
                                                viewModel.trustSenderForImages(thread.primarySenderEmail)
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            label = {
                                                Text(
                                                    "Always load for ${thread.primarySenderName.substringBefore(" ")}",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                    }

                                    if (hasUnsub) {
                                        AssistChip(
                                            onClick = {
                                                viewModel.unsubscribeThread(thread.id) { fallbackUrl ->
                                                    openExternalUrl(fallbackUrl)
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Outlined.Unsubscribe,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = if (thread.unsubscribeOneClick) "One-Tap Unsubscribe" else "Unsubscribe",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        )
                                    }
                            }

                            AnimatedVisibility(visible = showHeaderDetails) {
                                Column(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "From: ${thread.primarySenderName} <${thread.primarySenderEmail}>",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    threadInfo?.let { info ->
                                        AccountBadgePill(
                                            label = "${info.accountDisplayName} · ${info.accountEmail}",
                                            colorHex = info.accountColorHex
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                UndoSendBanner(pending = pendingUndo, onUndo = viewModel::cancelPendingUndoSend)

                if (settings.showQuickRepliesInChat && settings.quickResponses.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        settings.quickResponses.forEach { quickReply ->
                            AssistChip(
                                onClick = { viewModel.sendReply(threadId, quickReply) },
                                label = {
                                    Text(
                                        text = quickReply,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                },
                                shape = RoundedCornerShape(999.dp)
                            )
                        }
                    }
                }

                // SMS-style reply bar with Send Later clock & Send button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = draftReply,
                        onValueChange = { draftReply = it },
                        placeholder = {
                            Text("Reply to ${thread?.primarySenderName?.substringBefore(" ") ?: "thread"}...")
                        },
                        shape = RoundedCornerShape(26.dp),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    if (draftReply.isNotBlank()) {
                        IconButton(
                            onClick = { showScheduleReplyDialog = true },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ScheduleSend,
                                contentDescription = "Send reply later",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }

                    FilledIconButton(
                        onClick = {
                            if (draftReply.isNotBlank()) {
                                val textToSend = draftReply
                                draftReply = ""
                                viewModel.sendReply(threadId, textToSend)
                            }
                        },
                        enabled = draftReply.isNotBlank(),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send reply"
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (showOriginalEmailView) {
            OriginalEmailThreadView(
                thread = thread,
                accountEmail = threadInfo?.accountEmail.orEmpty(),
                accountColorHex = threadInfo?.accountColorHex ?: 0xFF1A73E8L,
                messages = messages,
                allowRemoteImages = allowRemoteImages,
                onOpenExternalUrl = { url -> openExternalUrl(url) },
                onDecryptPgp = { armored ->
                    if (OpenPgpHelper.isOpenKeychainInstalled(context)) {
                        runCatching { context.startActivity(OpenPgpHelper.buildDecryptIntent(armored)) }
                    } else {
                        Toast.makeText(context, "Install OpenKeychain to decrypt PGP messages", Toast.LENGTH_SHORT).show()
                        runCatching { context.startActivity(OpenPgpHelper.buildInstallOpenKeychainIntent()) }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Collapsible AI / On-Device Summary & Action Extraction Card
                if (insights != null) {
                    item(key = "thread_insights_card") {
                        ThreadInsightsCard(
                            insights = insights!!,
                            onDismiss = { insights = null }
                        )
                    }
                }

                itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                    val prev = messages.getOrNull(index - 1)
                    val next = messages.getOrNull(index + 1)

                    val currentDayHeader = formatChatDateHeader(msg.timestamp)
                    val prevDayHeader = prev?.let { formatChatDateHeader(it.timestamp) }
                    if (currentDayHeader != prevDayHeader) {
                        DateDividerPill(label = currentDayHeader)
                    }

                    val isLastFromSenderInGroup = next == null ||
                        next.isFromMe != msg.isFromMe ||
                        next.senderEmail != msg.senderEmail

                    val showSenderName = !msg.isFromMe &&
                        (prev == null || prev.isFromMe || prev.senderEmail != msg.senderEmail)

                    ChatEmailBubble(
                        message = msg,
                        showAvatar = !msg.isFromMe && isLastFromSenderInGroup,
                        showSenderLabel = showSenderName,
                        collapseQuotedByDefault = settings.collapseQuotedText,
                        remoteImagesAllowed = allowRemoteImages,
                        onOpenRemoteImageUrl = { url -> openExternalUrl(url) },
                        onDecryptPgp = { armored ->
                            if (OpenPgpHelper.isOpenKeychainInstalled(context)) {
                                runCatching { context.startActivity(OpenPgpHelper.buildDecryptIntent(armored)) }
                            } else {
                                Toast.makeText(context, "Install OpenKeychain to decrypt PGP messages", Toast.LENGTH_SHORT).show()
                                runCatching { context.startActivity(OpenPgpHelper.buildInstallOpenKeychainIntent()) }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showSnoozeDialog && thread != null) {
        TimePresetDialog(
            title = "Snooze Conversation",
            onDismiss = { showSnoozeDialog = false },
            onSelect = { preset ->
                showSnoozeDialog = false
                viewModel.snoozeThread(thread.id, preset.targetEpochMs, preset.label)
                onNavigateBack()
            }
        )
    }

    if (showScheduleReplyDialog && thread != null) {
        TimePresetDialog(
            title = "Schedule Reply",
            onDismiss = { showScheduleReplyDialog = false },
            onSelect = { preset ->
                showScheduleReplyDialog = false
                val text = draftReply
                draftReply = ""
                viewModel.scheduleReply(
                    threadId = thread.id,
                    toAddress = thread.primarySenderEmail,
                    subject = thread.subject,
                    body = text,
                    sendAtEpochMs = preset.targetEpochMs,
                    label = preset.label
                )
            }
        )
    }
}

@Composable
private fun ThreadInsightsCard(
    insights: ThreadInsights,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Thread Summary & Highlights",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(onClick = onDismiss) { Text("Hide") }
            }

            Text(
                text = insights.engineLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            insights.summaryBullets.forEach { bullet ->
                Text("• $bullet", style = MaterialTheme.typography.bodySmall)
            }

            if (insights.actionItems.isNotEmpty()) {
                Text("Next steps", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                insights.actionItems.forEach { action ->
                    Text("→ $action", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (insights.detectedAmounts.isNotEmpty() || insights.detectedDatesOrCodes.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    insights.detectedAmounts.forEach { amt ->
                        AssistChip(onClick = {}, label = { Text("💵 $amt", style = MaterialTheme.typography.labelSmall) })
                    }
                    insights.detectedDatesOrCodes.forEach { item ->
                        AssistChip(onClick = {}, label = { Text("📅 $item", style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        }
    }
}

@Composable
private fun DateDividerPill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ChatEmailBubble(
    message: EmailMessage,
    showAvatar: Boolean,
    showSenderLabel: Boolean,
    collapseQuotedByDefault: Boolean,
    remoteImagesAllowed: Boolean,
    onOpenRemoteImageUrl: (String) -> Unit,
    onDecryptPgp: (String) -> Unit
) {
    var quotedExpanded by remember(message.id) { mutableStateOf(!collapseQuotedByDefault) }
    val isMe = message.isFromMe
    val imageUrls = remember(message.remoteImageUrls) {
        message.remoteImageUrls.lines().filter { it.isNotBlank() }
    }

    val bubbleShape = if (isMe) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    }

    val bubbleContainer = if (isMe) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val bubbleContent = if (isMe) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMe) {
            if (showAvatar) {
                SenderAvatar(name = message.senderName, size = 30.dp)
            } else {
                Spacer(Modifier.width(30.dp))
            }
            Spacer(Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 296.dp)
        ) {
            if (showSenderLabel) {
                Text(
                    text = message.senderName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, bottom = 3.dp)
                )
            }

            Surface(
                shape = bubbleShape,
                color = bubbleContainer,
                contentColor = bubbleContent
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (message.isPgpEncrypted || message.isPgpSigned) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF188038).copy(alpha = 0.2f),
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clickable { onDecryptPgp(message.bodyPlain) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (message.isPgpEncrypted) "PGP Encrypted · Tap to decrypt via OpenKeychain" else "PGP Signed · Tap to verify",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = message.bodyPlain,
                        style = MaterialTheme.typography.bodyLarge
                    )

                    if (imageUrls.isNotEmpty() && remoteImagesAllowed) {
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            imageUrls.take(12).forEach { imgUrl ->
                                InlineRemoteImage(
                                    url = imgUrl,
                                    onClick = {
                                        if (imgUrl.startsWith("https://", ignoreCase = true) ||
                                            imgUrl.startsWith("http://", ignoreCase = true)
                                        ) {
                                            onOpenRemoteImageUrl(imgUrl)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (message.attachmentNames.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bubbleContent.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.AttachFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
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

                    if (message.bodyQuoted.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (quotedExpanded) "Hide quoted email" else "••• Show quoted email",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = bubbleContent.copy(alpha = 0.75f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { quotedExpanded = !quotedExpanded }
                                .padding(vertical = 2.dp)
                        )
                        AnimatedVisibility(visible = quotedExpanded) {
                            Text(
                                text = message.bodyQuoted,
                                style = MaterialTheme.typography.bodySmall,
                                color = bubbleContent.copy(alpha = 0.72f),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formatBubbleTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isMe) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = "Sent",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
