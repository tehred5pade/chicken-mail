package com.chicken.mail.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.MailFolder
import com.chicken.mail.data.model.SidebarItem
import com.chicken.mail.data.model.SwipeAction
import com.chicken.mail.data.model.ThreadWithAccount
import com.chicken.mail.data.model.UiStyle
import com.chicken.mail.ui.components.ChickenLogo
import com.chicken.mail.ui.components.SenderAvatar
import com.chicken.mail.ui.components.TimePresetDialog
import com.chicken.mail.ui.components.UndoSendBanner
import com.chicken.mail.ui.components.formatRelativeTimestamp
import com.chicken.mail.ui.theme.AppleColors
import com.chicken.mail.ui.theme.LocalUiStyle
import com.chicken.mail.ui.theme.ThunderbirdColors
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
    val totalLoadedMessages by viewModel.totalLoadedMessages.collectAsStateWithLifecycle()
    val isLoadingOlderEmails by viewModel.isLoadingOlderEmails.collectAsStateWithLifecycle()
    val loadingOlderTargetCount by viewModel.loadingOlderTargetCount.collectAsStateWithLifecycle()
    val pendingUndo by viewModel.pendingUndoSend.collectAsStateWithLifecycle()
    val updateState by viewModel.updateUiState.collectAsStateWithLifecycle()

    val uiStyle = LocalUiStyle.current
    val isThunderbird = uiStyle == UiStyle.THUNDERBIRD

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showEditSidebarDialog by remember { mutableStateOf(false) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var snoozeTargetThreadId by remember { mutableStateOf<String?>(null) }
    var thunderbirdSearchOpen by remember { mutableStateOf(false) }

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
                hiddenSidebarItems = settings.hiddenSidebarItems,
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
                },
                onEditSidebar = { showEditSidebarDialog = true }
            )
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = {
                Column {
                    UndoSendBanner(pending = pendingUndo, onUndo = viewModel::cancelPendingUndoSend)
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(if (isThunderbird) 10.dp else 14.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            actionColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isThunderbird) MaterialTheme.colorScheme.surfaceContainerLow
                            else MaterialTheme.colorScheme.surface
                        )
                ) {
                    if (isThunderbird) {
                        ThunderbirdInboxHeader(
                            title = filterDisplayTitle(filter, accounts),
                            unreadCount = unreadCount,
                            totalCount = threads.size,
                            isRefreshing = isRefreshing,
                            searchOpen = thunderbirdSearchOpen || searchQuery.isNotEmpty(),
                            query = searchQuery,
                            onQueryChange = viewModel::updateSearchQuery,
                            onOpenSearch = { thunderbirdSearchOpen = true },
                            onCloseSearch = {
                                thunderbirdSearchOpen = false
                                viewModel.updateSearchQuery("")
                            },
                            onMenuClick = { scope.launch { drawerState.open() } }
                        )
                    } else {
                        Box(modifier = Modifier.statusBarsPadding()) {
                            AppleMailInboxHeader(
                                title = filterDisplayTitle(filter, accounts),
                                query = searchQuery,
                                onQueryChange = viewModel::updateSearchQuery,
                                onMailboxesClick = { scope.launch { drawerState.open() } }
                            )
                        }
                    }

                    val latestRelease = updateState.availableRelease
                    if (com.chicken.mail.BuildConfig.ENABLE_SELF_UPDATER && latestRelease != null && searchQuery.isBlank()) {
                        Surface(
                            onClick = viewModel::openUpdateDialog,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${latestRelease.title} is available",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (filter == InboxFilter.Folder(MailFolder.TRASH) && searchQuery.isBlank() && threads.isNotEmpty()) {
                        Surface(
                            onClick = { showEmptyTrashDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${threads.size} in Trash",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Clear Trash",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    if (screenerCount > 0 && filter == InboxFilter.UnifiedInbox && searchQuery.isBlank()) {
                        Surface(
                            onClick = onOpenScreener,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "$screenerCount new sender(s) in Screener",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Review",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (isThunderbird && isRefreshing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        )
                    } else {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            },
            bottomBar = {
                if (!isThunderbird) {
                    AppleMailBottomBar(
                        isRefreshing = isRefreshing,
                        unreadCount = unreadCount,
                        totalCount = threads.size,
                        onCompose = onOpenCompose
                    )
                }
            },
            floatingActionButton = {
                if (isThunderbird) {
                    ExtendedFloatingActionButton(
                        onClick = onOpenCompose,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp),
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Compose",
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        text = {
                            Text(
                                text = "Compose",
                                fontWeight = FontWeight.Medium
                            )
                        }
                    )
                }
            }
        ) { innerPadding ->
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshNow() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (threads.isEmpty() && searchQuery.isBlank()) {
                    EmptyInboxState(
                        hasAccounts = accounts.isNotEmpty(),
                        filterLabel = filterDisplayTitle(filter, accounts),
                        onAddAccount = onOpenAddAccount
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (isThunderbird) 88.dp else 16.dp)
                    ) {
                        if (searchQuery.isNotBlank()) {
                            item(key = "section_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${threads.size} Result${if (threads.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$totalLoadedMessages loaded",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (threads.isEmpty() && searchQuery.isNotBlank()) {
                            item(key = "search_no_local_matches") {
                                Text(
                                    text = "No matches for \"${searchQuery.trim()}\" in the $totalLoadedMessages loaded emails yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                )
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

                        if (searchQuery.isNotBlank() && accounts.isNotEmpty()) {
                            item(key = "search_load_more") {
                                SearchLoadMoreCard(
                                    loadedCount = totalLoadedMessages,
                                    isLoading = isLoadingOlderEmails,
                                    loadingTargetCount = loadingOlderTargetCount,
                                    onLoadMore = { count -> viewModel.loadMoreOlderEmails(count) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditSidebarDialog) {
        AlertDialog(
            onDismissRequest = { showEditSidebarDialog = false },
            title = { Text("Customize Sidebar", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Choose which folders and shortcuts appear in the sidebar. Accounts and Settings are always shown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    SidebarItem.entries.forEach { item ->
                        val isVisible = item.name !in settings.hiddenSidebarItems
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.setSidebarItemVisible(item, !isVisible) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isVisible,
                                onCheckedChange = { checked ->
                                    viewModel.setSidebarItemVisible(item, checked)
                                }
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEditSidebarDialog = false }) { Text("Done") }
            }
        )
    }

    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            title = { Text("Clear Trash?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Permanently delete all ${threads.size} conversation(s) in Trash and empty Trash on your connected mail server(s)? This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashDialog = false
                        viewModel.clearTrash()
                    }
                ) {
                    Text("Clear Trash", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) { Text("Cancel") }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThunderbirdInboxHeader(
    title: String,
    unreadCount: Int,
    totalCount: Int,
    isRefreshing: Boolean,
    searchOpen: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onMenuClick: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        navigationIcon = {
            IconButton(onClick = if (searchOpen) onCloseSearch else onMenuClick) {
                Icon(
                    imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Menu,
                    contentDescription = if (searchOpen) "Close search" else "Open menu",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        title = {
            if (searchOpen) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search mail…",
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
            } else {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isRefreshing -> "Checking mail…"
                            unreadCount > 0 -> "$unreadCount unread · $totalCount messages"
                            else -> "$totalCount messages"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        },
        actions = {
            if (searchOpen) {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                IconButton(onClick = onOpenSearch) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    )
}

@Composable
private fun AppleMailInboxHeader(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onMailboxesClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 8.dp)
    ) {
        // Classic Apple Mail top-left "< Mailboxes" blue navigation button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onMailboxesClick)
                .padding(end = 8.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Open Mailboxes",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = "Mailboxes",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(2.dp))

        // Apple iOS Large Bold Title
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(8.dp))

        // Compact iOS rounded-rectangle Search bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f))
                            .clickable { onQueryChange("") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleMailBottomBar(
    isRefreshing: Boolean,
    unreadCount: Int,
    totalCount: Int,
    onCompose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.width(40.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isRefreshing) "Checking for Mail..." else "Updated Just Now",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (unreadCount > 0) "$unreadCount Unread" else "$totalCount Messages",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onCompose,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Compose",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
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
                    SwipeAction.ARCHIVE -> AppleColors.SystemPurpleLight
                    SwipeAction.SNOOZE -> AppleColors.SystemIndigo
                    SwipeAction.FLAG -> AppleColors.SystemOrangeLight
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
    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD
    val thread = item.thread
    val unread = thread.isUnread
    val weight = if (unread) FontWeight.Bold else FontWeight.Normal
    val surfaceColor = MaterialTheme.colorScheme.surface
    val unreadHighlightColor = MaterialTheme.colorScheme.primaryContainer
        .copy(alpha = if (isThunderbird) 0.34f else 0.42f)
        .compositeOver(surfaceColor)
    val rowBackground by animateColorAsState(
        targetValue = if (unread) unreadHighlightColor else surfaceColor,
        label = "unread_row_bg"
    )
    val accountColor = Color(item.accountColorHex)
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        color = rowBackground,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (isThunderbird) {
                        // Classic Thunderbird / K-9 Mail per-account color stripe on left edge
                        drawRect(
                            color = if (unread) accountColor else accountColor.copy(alpha = 0.42f),
                            topLeft = Offset.Zero,
                            size = Size(4.dp.toPx(), size.height)
                        )
                    } else if (unread) {
                        drawRect(
                            color = accentColor,
                            topLeft = Offset.Zero,
                            size = Size(3.5.dp.toPx(), size.height)
                        )
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isThunderbird) 14.dp else 12.dp,
                        end = 12.dp,
                        top = 6.dp,
                        bottom = 6.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.width(50.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SenderAvatar(
                        name = thread.primarySenderName,
                        size = 38.dp,
                        accountDotColor = accountColor,
                        dotBorderColor = rowBackground
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatRelativeTimestamp(thread.latestTimestamp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = thread.primarySenderName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = weight,
                            color = if (unread) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (thread.messageCount > 1) {
                            Spacer(Modifier.width(5.dp))
                            if (isThunderbird) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (unread) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "${thread.messageCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (unread) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "${thread.messageCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (thread.hasPgpEncryption) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "PGP Encrypted",
                                modifier = Modifier.size(13.dp),
                                tint = Color(0xFF188038)
                            )
                        }
                        if (thread.trackersBlockedCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = "Trackers blocked",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (thread.hasAttachments) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = "Has attachments",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = thread.subject,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (unread) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = thread.snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unread) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (thread.isFlagged) {
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = onToggleFlag,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Starred",
                            tint = if (isThunderbird) ThunderbirdColors.StarAmber else AppleColors.SystemOrangeLight,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = if (isThunderbird) Modifier.fillMaxWidth() else Modifier.padding(start = 70.dp)
            )
        }
    }
}

@Composable
private fun SearchLoadMoreCard(
    loadedCount: Int,
    isLoading: Boolean,
    loadingTargetCount: Int?,
    onLoadMore: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Search deeper in your mailbox",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isLoading) {
                    "Loading up to ${loadingTargetCount ?: 100} older emails from your account(s)…"
                } else {
                    "Currently searching $loadedCount loaded emails. Load more older emails from the server:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Syncing older emails… results update live",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(100, 500, 1000).forEach { count ->
                        FilledTonalButton(
                            onClick = { onLoadMore(count) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "+${if (count == 1000) "1,000" else count}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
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
    hiddenSidebarItems: Set<String>,
    onSelectFilter: (InboxFilter) -> Unit,
    onOpenScreener: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onTestNotification: () -> Unit,
    onEditSidebar: () -> Unit
) {
    fun isShown(item: SidebarItem): Boolean = item.name !in hiddenSidebarItems

    val mailboxRows = buildList<Triple<String, Pair<ImageVector, Color>, Pair<Int, Pair<Boolean, () -> Unit>>>> {
        if (isShown(SidebarItem.ALL_INBOXES)) {
            add(Triple("All Inboxes", Icons.Outlined.AllInbox to MaterialTheme.colorScheme.primary, unreadCount to ((selectedFilter == InboxFilter.UnifiedInbox) to { onSelectFilter(InboxFilter.UnifiedInbox) })))
        }
        if (isShown(SidebarItem.FLAGGED)) {
            add(Triple("Flagged", Icons.Rounded.Star to AppleColors.SystemOrangeLight, 0 to ((selectedFilter == InboxFilter.Flagged) to { onSelectFilter(InboxFilter.Flagged) })))
        }
        if (isShown(SidebarItem.SCREENER)) {
            add(Triple("Sender Screener", Icons.Outlined.VerifiedUser to AppleColors.SystemGreenLight, screenerCount to (false to onOpenScreener)))
        }
        if (isShown(SidebarItem.NEWSLETTERS)) {
            add(Triple("Newsletters & Feeds", Icons.Outlined.Newspaper to AppleColors.SystemIndigo, newsletterCount to ((selectedFilter == InboxFilter.Folder(MailFolder.NEWSLETTERS)) to { onSelectFilter(InboxFilter.Folder(MailFolder.NEWSLETTERS)) })))
        }
        if (isShown(SidebarItem.SNOOZED)) {
            add(Triple("Snoozed", Icons.Outlined.Schedule to AppleColors.SystemPurpleLight, snoozedCount to ((selectedFilter == InboxFilter.Folder(MailFolder.SNOOZED)) to { onSelectFilter(InboxFilter.Folder(MailFolder.SNOOZED)) })))
        }
        if (isShown(SidebarItem.SENT)) {
            add(Triple("Sent", Icons.AutoMirrored.Outlined.Send to MaterialTheme.colorScheme.primary, 0 to ((selectedFilter == InboxFilter.Folder(MailFolder.SENT)) to { onSelectFilter(InboxFilter.Folder(MailFolder.SENT)) })))
        }
        if (isShown(SidebarItem.ARCHIVE)) {
            add(Triple("Archive", Icons.Outlined.Archive to MaterialTheme.colorScheme.primary, 0 to ((selectedFilter == InboxFilter.Folder(MailFolder.ARCHIVE)) to { onSelectFilter(InboxFilter.Folder(MailFolder.ARCHIVE)) })))
        }
        if (isShown(SidebarItem.TRASH)) {
            add(Triple("Trash", Icons.Outlined.Delete to MaterialTheme.colorScheme.error, 0 to ((selectedFilter == InboxFilter.Folder(MailFolder.TRASH)) to { onSelectFilter(InboxFilter.Folder(MailFolder.TRASH)) })))
        }
    }

    val isThunderbird = LocalUiStyle.current == UiStyle.THUNDERBIRD

    if (isThunderbird) {
        ModalDrawerSheet(
            modifier = Modifier.width(304.dp),
            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            // Thunderbird Android tonal header banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(start = 18.dp, end = 8.dp, top = 18.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChickenLogo(size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chicken",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "SMS-style emails",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEditSidebar) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Customize sidebar",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp)
            ) {
                mailboxRows.forEach { (label, iconPair, statePair) ->
                    val (icon, tint) = iconPair
                    val (count, clickPair) = statePair
                    val (selected, onClick) = clickPair
                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        selected = selected,
                        onClick = onClick,
                        icon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else tint,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        badge = if (count > 0) {
                            {
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else null,
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                Text(
                    text = "Accounts",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                )

                accounts.forEach { account ->
                    val selected = selectedFilter == InboxFilter.SingleAccount(account.id)
                    NavigationDrawerItem(
                        label = {
                            Column {
                                Text(
                                    text = account.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = account.emailAddress,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = selected,
                        onClick = { onSelectFilter(InboxFilter.SingleAccount(account.id)) },
                        icon = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(account.colorHex))
                            )
                        },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }

                NavigationDrawerItem(
                    label = {
                        Text(
                            text = "Add account",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    selected = false,
                    onClick = onAddAccount,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                if (isShown(SidebarItem.TEST_NOTIFICATION)) {
                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = "Test push notification",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        selected = false,
                        onClick = onTestNotification,
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }

                NavigationDrawerItem(
                    label = {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    selected = false,
                    onClick = onOpenSettings,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )

                Spacer(Modifier.height(16.dp))
            }
        }
        return
    }

    ModalDrawerSheet(
        modifier = Modifier.width(310.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        // Apple Mailboxes top bar with blue "Edit" button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChickenLogo(size = 38.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Chicken",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "SMS-style emails",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onEditSidebar) {
                Text(
                    text = "Edit",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mailboxes grouped iOS card
            if (mailboxRows.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        mailboxRows.forEachIndexed { idx, (label, iconPair, statePair) ->
                            val (icon, tint) = iconPair
                            val (count, clickPair) = statePair
                            val (selected, onClick) = clickPair
                            AppleMailboxRow(
                                label = label,
                                icon = icon,
                                iconTint = tint,
                                count = count,
                                selected = selected,
                                onClick = onClick
                            )
                            if (idx < mailboxRows.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(start = 46.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Accounts grouped iOS card (always shown — cannot be hidden)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "ACCOUNTS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp)
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        accounts.forEachIndexed { idx, account ->
                            val selected = selectedFilter == InboxFilter.SingleAccount(account.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else Color.Transparent
                                    )
                                    .clickable { onSelectFilter(InboxFilter.SingleAccount(account.id)) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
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
                                    Text(
                                        text = account.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = account.emailAddress,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(start = 38.dp)
                            )
                        }
                        AppleMailboxRow(
                            label = "Add Account",
                            icon = Icons.Outlined.PersonAdd,
                            iconTint = MaterialTheme.colorScheme.primary,
                            count = 0,
                            selected = false,
                            onClick = onAddAccount
                        )
                    }
                }
            }

            // Settings & Tools grouped iOS card (Settings always shown — cannot be hidden)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (isShown(SidebarItem.TEST_NOTIFICATION)) {
                        AppleMailboxRow(
                            label = "Test Push Notification",
                            icon = Icons.Outlined.NotificationsActive,
                            iconTint = MaterialTheme.colorScheme.primary,
                            count = 0,
                            selected = false,
                            onClick = onTestNotification
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(start = 46.dp)
                        )
                    }
                    AppleMailboxRow(
                        label = "Settings",
                        icon = Icons.Outlined.Settings,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        count = 0,
                        selected = false,
                        onClick = onOpenSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleMailboxRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp)
        )
    }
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
