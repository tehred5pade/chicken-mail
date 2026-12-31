package com.chicken.mail.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.UiStyle
import com.chicken.mail.data.privacy.OpenPgpHelper
import com.chicken.mail.ui.components.InlineRemoteImage
import com.chicken.mail.ui.components.OriginalEmailThreadView
import com.chicken.mail.ui.components.SenderAvatar
import com.chicken.mail.ui.components.TimePresetDialog
import com.chicken.mail.ui.components.UndoSendBanner
import com.chicken.mail.ui.components.formatBubbleTime
import com.chicken.mail.ui.components.formatChatDateHeader
import com.chicken.mail.ui.theme.AppleColors
import com.chicken.mail.ui.theme.LocalUiStyle
import com.chicken.mail.ui.theme.ThunderbirdColors
import com.chicken.mail.ui.viewmodel.MailViewModel

/**
 * Swipe-navigable Apple iOS Mail / iMessage thread viewer:
 * - Ordered newest-first (matching the Inbox list):
 *   - Swipe RIGHT -> next newer email (page - 1)
 *   - Swipe LEFT  -> previous older email (page + 1)
 * - Automatically displays suspected business emails in clean Original Email View
 *   and individual conversations in iMessage-style Chat View.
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

    // Automatically mark opened or swiped-to email as read (checks Room directly so cold notification opens work)
    LaunchedEffect(pagerState.currentPage, pagerThreadIds) {
        val activeId = pagerThreadIds.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        viewModel.markThreadReadIfUnread(activeId)
    }

    HorizontalPager(
        state = pagerState,
        key = { page -> pagerThreadIds[page] },
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val pageThreadId = pagerThreadIds[page]
        ChatThreadPage(
            threadId = pageThreadId,
            isActivePage = pagerState.currentPage == page,
            viewModel = viewModel,
            onNavigateBack = onNavigateBack
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatThreadPage(
    threadId: String,
    isActivePage: Boolean,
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
    var loadImagesForThisEmail by remember(threadId) { mutableStateOf(false) }
    var showSnoozeDialog by remember(threadId) { mutableStateOf(false) }
    var showScheduleReplyDialog by remember(threadId) { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val thread = threadInfo?.thread
    val showOriginalEmailView = remember(thread, messages) {
        com.chicken.mail.data.privacy.SenderClassifier.isSuspectedBusiness(thread, messages)
    }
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

    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD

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
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SenderAvatar(
                                name = thread?.primarySenderName ?: "?",
                                size = 32.dp,
                                accountDotColor = threadInfo?.let { Color(it.accountColorHex) }
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = thread?.primarySenderName ?: "Mail",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isThunderbird) FontWeight.Medium else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isThunderbird && !thread?.subject.isNullOrBlank()) {
                                    Text(
                                        text = thread?.subject.orEmpty(),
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
                            val actionTint = if (isThunderbird) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                            IconButton(onClick = { showSnoozeDialog = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = "Snooze",
                                    tint = actionTint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            IconButton(onClick = { viewModel.toggleFlag(thread.id) }) {
                                Icon(
                                    imageVector = if (thread.isFlagged) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Flag",
                                    tint = if (thread.isFlagged) {
                                        if (isThunderbird) ThunderbirdColors.StarAmber else AppleColors.SystemOrangeLight
                                    } else {
                                        actionTint
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            IconButton(onClick = {
                                viewModel.archiveThread(thread.id)
                                onNavigateBack()
                            }) {
                                Icon(
                                    imageVector = Icons.Outlined.Archive,
                                    contentDescription = "Archive",
                                    tint = actionTint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            IconButton(onClick = {
                                viewModel.deleteThread(thread.id)
                                onNavigateBack()
                            }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Delete",
                                    tint = if (isThunderbird) actionTint else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                )

                // Only show a slim remote-image bar when the user opted into blocking images
                if (thread != null && totalBlockedRemoteImages > 0 && !allowRemoteImages) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Remote images hidden",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "Load",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { loadImagesForThisEmail = true }
                            )
                            Text(
                                text = "Always",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable {
                                    loadImagesForThisEmail = true
                                    viewModel.trustSenderForImages(thread.primarySenderEmail)
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isThunderbird) MaterialTheme.colorScheme.surfaceContainerLow
                        else MaterialTheme.colorScheme.surface
                    )
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                UndoSendBanner(pending = pendingUndo, onUndo = viewModel::cancelPendingUndoSend)

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )

                // Reply bar (Apple iMessage capsule or Thunderbird Material 3 composer)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Surface(
                        shape = RoundedCornerShape(if (isThunderbird) 24.dp else 20.dp),
                        color = if (isThunderbird) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            if (isThunderbird) 1.dp else 0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            if (draftReply.isEmpty()) {
                                Text(
                                    text = "Reply to ${thread?.primarySenderName?.substringBefore(" ") ?: "sender"}...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = draftReply,
                                onValueChange = { draftReply = it },
                                maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (draftReply.isNotBlank()) {
                        IconButton(
                            onClick = { showScheduleReplyDialog = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ScheduleSend,
                                contentDescription = "Send reply later",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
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
                        shape = if (isThunderbird) RoundedCornerShape(14.dp) else CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (isThunderbird) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.ArrowUpward,
                            contentDescription = "Send reply",
                            modifier = Modifier.size(if (isThunderbird) 19.dp else 20.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (showOriginalEmailView) {
            OriginalEmailThreadView(
                threadId = threadId,
                thread = thread,
                accountEmail = threadInfo?.accountEmail.orEmpty(),
                accountColorHex = threadInfo?.accountColorHex ?: 0xFF007AFFL,
                messages = messages,
                allowRemoteImages = allowRemoteImages,
                isActivePage = isActivePage,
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
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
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
private fun DateDividerPill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD
    var quotedExpanded by remember(message.id) { mutableStateOf(!collapseQuotedByDefault) }
    val isMe = message.isFromMe
    val imageUrls = remember(message.remoteImageUrls) {
        message.remoteImageUrls.lines().filter { it.isNotBlank() }
    }

    val bubbleShape = if (isThunderbird) {
        if (isMe) {
            RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
        } else {
            RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)
        }
    } else {
        if (isMe) {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
        } else {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
        }
    }

    val bubbleContainer = when {
        isThunderbird && isMe -> MaterialTheme.colorScheme.primaryContainer
        isThunderbird && !isMe -> MaterialTheme.colorScheme.surfaceContainerLow
        isMe -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val bubbleContent = when {
        isThunderbird && isMe -> MaterialTheme.colorScheme.onPrimaryContainer
        isThunderbird && !isMe -> MaterialTheme.colorScheme.onSurface
        isMe -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bubbleBorder = if (isThunderbird && !isMe) {
        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    } else null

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
                contentColor = bubbleContent,
                border = bubbleBorder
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
