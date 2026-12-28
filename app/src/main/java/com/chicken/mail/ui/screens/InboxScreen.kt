package com.chicken.mail.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.SwipeAction
import com.chicken.mail.data.model.ThreadWithAccount
import com.chicken.mail.ui.components.AccountBadgePill
import com.chicken.mail.ui.components.ChickenLogo
import com.chicken.mail.ui.components.SenderAvatar
import com.chicken.mail.ui.components.TimePresetDialog
import com.chicken.mail.ui.components.UndoSendBanner
import com.chicken.mail.ui.components.formatRelativeTimestamp
import com.chicken.mail.ui.viewmodel.InboxFilter
import com.chicken.mail.ui.viewmodel.MailViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: MailViewModel,
    onOpenThread: (String) -> Unit,
    onOpenScreener: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenCompose: () -> Unit
) {
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val unreadCount by viewModel.totalUnreadCount.collectAsStateWithLifecycle()
    val screenerCount by viewModel.screenerCount.collectAsStateWithLifecycle()
    val snoozedCount by viewModel.snoozedCount.collectAsStateWithLifecycle()
    val newsletterCount by viewModel.newsletterCount.collectAsStateWithLifecycle()
    val pendingUndo by viewModel.pendingUndoSend.collectAsStateWithLifecycle()
    val updateState by viewModel.updateUiState.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val expandFab by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    var showAccountSwitcher by remember { mutableStateOf(false) }
    var snoozeTargetThreadId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    fun executeSwipeAction(action: SwipeAction, item: ThreadWithAccount) {
        when (action) {
            SwipeAction.TOGGLE_READ -> viewModel.markThreadRead(item.thread.id, isRead = item.thread.isUnread)
            SwipeAction.FLAG -> viewModel.toggleFlag(item.thread.id)
            SwipeAction.SNOOZE -> snoozeTargetThreadId = item.thread.id
            SwipeAction.ARCHIVE -> {
                viewModel.archiveThread(item.thread.id)
                scope.launch {
                    val res = snackbarHostState.showSnackbar("Archived", "Undo", duration = SnackbarDuration.Short)
                    if (res == SnackbarResult.ActionPerformed) viewModel.restoreToInbox(item.thread.id)
                }
            }
            SwipeAction.DELETE -> {
                viewModel.deleteThread(item.thread.id)
                scope.launch {
                    val res = snackbarHostState.showSnackbar("Moved to Trash", "Undo", duration = SnackbarDuration.Short)
                    if (res == SnackbarResult.ActionPerformed) viewModel.restoreToInbox(item.thread.id)
                }
            }
            SwipeAction.NONE -> Unit
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ChickenDrawerContent(
                accounts = accounts,
                selectedFilter = filter,
                unreadCount = unreadCount,
                screenerCount = screenerCount,
                snoozedCount = snoozedCount,
                newsletterCount = newsletterCount,
                onSelectFilter = { next ->
                    viewModel.selectFilter(next)
                    scope.launch { drawerState.close() }
                },
                onOpenScreener = {
                    scope.launch { drawerState.close() }
                    onOpenScreener()
                },
                onAddAccount = {
                    scope.launch { drawerState.close() }
                    onOpenAddAccount()
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
                onTestNotification = {
                    scope.launch { drawerState.close() }
                    viewModel.sendTestPushNotification()
                }
            )
        }
    ) {
        Scaffold(
            snackbarHost = {
                Column {
                    UndoSendBanner(pending = pendingUndo, onUndo = viewModel::cancelPendingUndoSend)
                    SnackbarHost(snackbarHostState)
                }
            },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .statusBarsPadding()
                ) {
                    GmailPillSearchBar(
                        query = searchQuery,
                        onQueryChange = viewModel::updateSearchQuery,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onAccountAvatarClick = { showAccountSwitcher = true },
                        activeAccountsCount = accounts.count { it.enabled }
                    )

                    val latestRelease = updateState.availableRelease
                    if (latestRelease != null && searchQuery.isBlank()) {
                        Surface(
                            onClick = viewModel::openUpdateDialog,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${latestRelease.title} is available on GitHub",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (screenerCount > 0 && filter == InboxFilter.UnifiedInbox && searchQuery.isBlank()) {
                        Surface(
                            onClick = onOpenScreener,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$screenerCount new sender(s) waiting in Screener",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Review",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (accounts.size > 1 && searchQuery.isBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = filter == InboxFilter.UnifiedInbox,
                                onClick = { viewModel.selectFilter(InboxFilter.UnifiedInbox) },
                                label = { Text("All Inboxes") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.AllInbox,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                            accounts.filter { it.enabled }.forEach { account ->
                                FilterChip(
                                    selected = filter == InboxFilter.SingleAccount(account.id),
                                    onClick = { viewModel.selectFilter(InboxFilter.SingleAccount(account.id)) },
                                    label = { Text(account.displayName, maxLines = 1) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(account.colorHex))
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = onOpenCompose,
                    expanded = expandFab,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = { Icon(Icons.Outlined.Edit, contentDescription = "Compose") },
                    text = { Text("Compose", fontWeight = FontWeight.Medium) }
                )
            }
        ) { innerPadding ->
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshNow() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (threads.isEmpty()) {
                    EmptyInboxState(
                        hasAccounts = accounts.isNotEmpty(),
                        filterLabel = filterDisplayTitle(filter, accounts),
                        onAddAccount = onOpenAddAccount
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        item(key = "section_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = filterDisplayTitle(filter, accounts).uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (filter == InboxFilter.UnifiedInbox && unreadCount > 0) {
                                    Text(
                                        text = "$unreadCount unread",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        items(threads, key = { it.thread.id }) { item ->
                            SwipeableEmailRow(
                                item = item,
                                showAccountBadge = filter !is InboxFilter.SingleAccount,
                                swipeRightAction = settings.swipeRightAction,
                                swipeLeftAction = settings.swipeLeftAction,
                                onClick = {
                                    if (item.thread.isUnread) {
                                        viewModel.markThreadRead(item.thread.id, isRead = true)
                                    }
                                    onOpenThread(item.thread.id)
                                },
                                onToggleFlag = { viewModel.toggleFlag(item.thread.id) },
                                onSwipeRight = { executeSwipeAction(settings.swipeRightAction, item) },
                                onSwipeLeft = { executeSwipeAction(settings.swipeLeftAction, item) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAccountSwitcher) {
        AccountSwitcherDialog(
            accounts = accounts,
            onDismiss = { showAccountSwitcher = false },
            onSelectAll = {
                viewModel.selectFilter(InboxFilter.UnifiedInbox)
                showAccountSwitcher = false
            },
            onSelectAccount = { acctId ->
                viewModel.selectFilter(InboxFilter.SingleAccount(acctId))
                showAccountSwitcher = false
            },
            onAddAccount = {
                showAccountSwitcher = false
                onOpenAddAccount()
            },
            onOpenSettings = {
                showAccountSwitcher = false
                onOpenSettings()
            }
        )
    }

    val pendingSnoozeId = snoozeTargetThreadId
    if (pendingSnoozeId != null) {
        TimePresetDialog(
            title = "Snooze Conversation",
            onDismiss = { snoozeTargetThreadId = null },
            onSelect = { preset ->
                snoozeTargetThreadId = null
                viewModel.snoozeThread(pendingSnoozeId, preset.targetEpochMs, preset.label)
            }
        )
    }
}

@Composable
private fun GmailPillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onMenuClick: () -> Unit,
    onAccountAvatarClick: () -> Unit,
    activeAccountsCount: Int
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onMenuClick) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "Open navigation menu",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search in Chicken mail",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                }
            }

            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clickable(onClick = onAccountAvatarClick)
            ) {
                ChickenLogo(size = 34.dp)
                if (activeAccountsCount > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeAccountsCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableEmailRow(
    item: ThreadWithAccount,
    showAccountBadge: Boolean,
    swipeRightAction: SwipeAction,
    swipeLeftAction: SwipeAction,
    onClick: () -> Unit,
    onToggleFlag: () -> Unit,
    onSwipeRight: () -> Unit,
    onSwipeLeft: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (swipeRightAction != SwipeAction.NONE) onSwipeRight()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (swipeLeftAction != SwipeAction.NONE) onSwipeLeft()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = swipeRightAction != SwipeAction.NONE,
        enableDismissFromEndToStart = swipeLeftAction != SwipeAction.NONE,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val activeAction = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> swipeRightAction
                SwipeToDismissBoxValue.EndToStart -> swipeLeftAction
                else -> SwipeAction.NONE
            }
            val bgColor by animateColorAsState(
                targetValue = when (activeAction) {
                    SwipeAction.DELETE -> MaterialTheme.colorScheme.error
                    SwipeAction.ARCHIVE -> Color(0xFF188038)
                    SwipeAction.SNOOZE -> Color(0xFFE37400)
                    SwipeAction.FLAG -> Color(0xFFF4B400)
                    SwipeAction.TOGGLE_READ -> MaterialTheme.colorScheme.primary
                    SwipeAction.NONE -> Color.Transparent
                },
                label = "swipe_bg"
            )
            val alignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                Alignment.CenterStart
            } else {
                Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 24.dp),
                contentAlignment = alignment
            ) {
                val icon = when (activeAction) {
                    SwipeAction.DELETE -> Icons.Outlined.Delete
                    SwipeAction.ARCHIVE -> Icons.Outlined.Archive
                    SwipeAction.SNOOZE -> Icons.Outlined.Schedule
                    SwipeAction.FLAG -> Icons.Rounded.Star
                    SwipeAction.TOGGLE_READ -> if (item.thread.isUnread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread
                    SwipeAction.NONE -> null
                }
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = activeAction.label,
                        tint = Color.White
                    )
                }
            }
        }
    ) {
        EmailListRow(
            item = item,
            showAccountBadge = showAccountBadge,
            onClick = onClick,
            onToggleFlag = onToggleFlag
        )
    }
}

@Composable
private fun EmailListRow(
    item: ThreadWithAccount,
    showAccountBadge: Boolean,
    onClick: () -> Unit,
    onToggleFlag: () -> Unit
) {
    val thread = item.thread
    val unread = thread.isUnread
    val weight = if (unread) FontWeight.Bold else FontWeight.Normal

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            SenderAvatar(
                name = thread.primarySenderName,
                size = 42.dp,
                accountDotColor = if (showAccountBadge) Color(item.accountColorHex) else null
            )

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = thread.primarySenderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = weight,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (thread.messageCount > 1) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${thread.messageCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (thread.hasPgpEncryption) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "PGP Encrypted",
                            modifier = Modifier.size(14.dp).padding(end = 2.dp),
                            tint = Color(0xFF188038)
                        )
                    }
                    if (thread.trackersBlockedCount > 0) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Trackers blocked",
                            modifier = Modifier.size(14.dp).padding(end = 2.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (thread.hasAttachments) {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = "Has attachments",
                            modifier = Modifier.size(15.dp).padding(end = 2.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatRelativeTimestamp(thread.latestTimestamp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(2.dp))

                Text(
                    text = thread.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = thread.snippet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleFlag,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (thread.isFlagged) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (thread.isFlagged) "Unflag" else "Flag",
                            tint = if (thread.isFlagged) Color(0xFFF4B400) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (showAccountBadge) {
                    Spacer(Modifier.height(2.dp))
                    AccountBadgePill(
                        label = item.accountDisplayName,
                        colorHex = item.accountColorHex
                    )
                }
            }
        }
    }
}

@Composable
private fun ChickenDrawerContent(
    accounts: List<EmailAccount>,
    selectedFilter: InboxFilter,
    unreadCount: Int,
    screenerCount: Int,
    snoozedCount: Int,
    newsletterCount: Int,
    onSelectFilter: (InboxFilter) -> Unit,
    onOpenScreener: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onTestNotification: () -> Unit
) {
    ModalDrawerSheet(modifier = Modifier.width(304.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChickenLogo(size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Chicken",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Local-first text-style mail",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.AllInbox, contentDescription = null) },
            label = { Text("All Inboxes", fontWeight = FontWeight.Medium) },
            badge = { if (unreadCount > 0) Text("$unreadCount") },
            selected = selectedFilter == InboxFilter.UnifiedInbox,
            onClick = { onSelectFilter(InboxFilter.UnifiedInbox) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.VerifiedUser, contentDescription = null) },
            label = { Text("Sender Screener") },
            badge = { if (screenerCount > 0) Text("$screenerCount") },
            selected = false,
            onClick = onOpenScreener,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.Newspaper, contentDescription = null) },
            label = { Text("Newsletters & Feeds") },
            badge = { if (newsletterCount > 0) Text("$newsletterCount") },
            selected = selectedFilter == InboxFilter.Folder(MailFolder.NEWSLETTERS),
            onClick = { onSelectFilter(InboxFilter.Folder(MailFolder.NEWSLETTERS)) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
            label = { Text("Snoozed") },
            badge = { if (snoozedCount > 0) Text("$snoozedCount") },
            selected = selectedFilter == InboxFilter.Folder(MailFolder.SNOOZED),
            onClick = { onSelectFilter(InboxFilter.Folder(MailFolder.SNOOZED)) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Rounded.Star, contentDescription = null) },
            label = { Text("Flagged / Starred") },
            selected = selectedFilter == InboxFilter.Flagged,
            onClick = { onSelectFilter(InboxFilter.Flagged) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null) },
            label = { Text("Sent") },
            selected = selectedFilter == InboxFilter.Folder(MailFolder.SENT),
            onClick = { onSelectFilter(InboxFilter.Folder(MailFolder.SENT)) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
            label = { Text("Archive") },
            selected = selectedFilter == InboxFilter.Folder(MailFolder.ARCHIVE),
            onClick = { onSelectFilter(InboxFilter.Folder(MailFolder.ARCHIVE)) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            label = { Text("Trash") },
            selected = selectedFilter == InboxFilter.Folder(MailFolder.TRASH),
            onClick = { onSelectFilter(InboxFilter.Folder(MailFolder.TRASH)) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        Text(
            text = "ACCOUNTS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
        )

        accounts.forEach { account ->
            NavigationDrawerItem(
                icon = {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(account.colorHex))
                    )
                },
                label = {
                    Column {
                        Text(account.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            account.emailAddress,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                selected = selectedFilter == InboxFilter.SingleAccount(account.id),
                onClick = { onSelectFilter(InboxFilter.SingleAccount(account.id)) },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )
        }

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.PersonAdd, contentDescription = null) },
            label = { Text("Add email account") },
            selected = false,
            onClick = onAddAccount,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.NotificationsActive, contentDescription = null) },
            label = { Text("Test push notification") },
            selected = false,
            onClick = onTestNotification,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )

        NavigationDrawerItem(
            icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
            label = { Text("Settings") },
            selected = false,
            onClick = onOpenSettings,
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
    }
}

@Composable
private fun AccountSwitcherDialog(
    accounts: List<EmailAccount>,
    onDismiss: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onOpenSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { ChickenLogo(size = 48.dp) },
        title = { Text("Chicken Accounts", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSelectAll)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.AllInbox, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("All Inboxes (Unified)", fontWeight = FontWeight.SemiBold)
                            Text(
                                "${accounts.count { it.enabled }} accounts combined",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                accounts.forEach { account ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectAccount(account.id) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SenderAvatar(
                            name = account.displayName,
                            size = 36.dp,
                            accountDotColor = Color(account.colorHex)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(account.displayName, fontWeight = FontWeight.Medium)
                            Text(
                                account.emailAddress,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAddAccount) { Text("Add account") }
        },
        dismissButton = {
            TextButton(onClick = onOpenSettings) { Text("Settings") }
        }
    )
}

@Composable
private fun EmptyInboxState(
    hasAccounts: Boolean,
    filterLabel: String,
    onAddAccount: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ChickenLogo(size = 96.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = if (hasAccounts) "All caught up in $filterLabel" else "Welcome to Chicken",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (hasAccounts) {
                "Pull down to refresh or connect another email address."
            } else {
                "Connect Gmail or any IMAP email address to unify your inboxes and reply like text messages."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        if (hasAccounts) {
            TextButton(onClick = onAddAccount) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add email account")
            }
        } else {
            Button(onClick = onAddAccount) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Connect your first email")
            }
        }
    }
}

private fun filterDisplayTitle(filter: InboxFilter, accounts: List<EmailAccount>): String = when (filter) {
    InboxFilter.UnifiedInbox -> "All Inboxes"
    InboxFilter.Flagged -> "Flagged"
    is InboxFilter.Folder -> when (filter.folder) {
        MailFolder.INBOX -> "Inbox"
        MailFolder.SENT -> "Sent"
        MailFolder.ARCHIVE -> "Archive"
        MailFolder.TRASH -> "Trash"
        MailFolder.SNOOZED -> "Snoozed"
        MailFolder.NEWSLETTERS -> "Newsletters & Feeds"
        MailFolder.SCREENER -> "Screener"
    }
    is InboxFilter.SingleAccount ->
        accounts.firstOrNull { it.id == filter.accountId }?.displayName ?: "Account Inbox"
}
