package com.pockethub.ui.profile

import com.pockethub.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.pockethub.ui.components.SpectrumScaffold as Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.pockethub.ui.components.SpectrumTopBar as TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.data.local.AccountEntity
import com.pockethub.data.model.User
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.search.issueOwnerRepo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    onNavigateToSettings: () -> Unit,
    onNavigateToUserDetail: (String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToPR: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToUser: (String, Int) -> Unit = { _, _ -> },
    onNavigateToDownloads: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToOfflineRepos: () -> Unit = {},
    onNavigateToReposTab: (ReposTab) -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onBack: () -> Unit,
    showTopBar: Boolean = true,
    vm: ProfileViewModel = hiltViewModel(),
) {
    val user by vm.user.collectAsStateWithLifecycle()
    val isRefreshing by vm.isLoading.collectAsStateWithLifecycle()
    val listState = com.pockethub.ui.components.rememberRestorableListState(contentReady = user != null)
    val activeAccount by vm.activeAccount.collectAsStateWithLifecycle()
    val starredTotal by vm.starredTotal.collectAsStateWithLifecycle()
    val workTab by vm.workTab.collectAsStateWithLifecycle()
    val workItems by vm.workItems.collectAsStateWithLifecycle()
    val isLoadingWork by vm.isLoadingWork.collectAsStateWithLifecycle()
    val workError by vm.workError.collectAsStateWithLifecycle()

    // Followers / following bottom sheet — the stats row opens it in place
    // (same style as the user-detail sheet) instead of navigating away.
    // 0 = followers, 1 = following, -1 = hidden.
    var followSheetTab by rememberSaveable { mutableIntStateOf(-1) }
    val followers by vm.followers.collectAsStateWithLifecycle()
    val followingList by vm.followingList.collectAsStateWithLifecycle()
    val isLoadingFollowLists by vm.isLoadingFollowLists.collectAsStateWithLifecycle()
    val followListsFailed by vm.followListsFailed.collectAsStateWithLifecycle()
    val followListsPermission by vm.followListsPermission.collectAsStateWithLifecycle()

    // Unread badge for the top-right bell. When embedded in the home shell this
    // resolves to the same NotificationsViewModel the shell holds (same nav
    // entry scope); standalone it fetches its own.
    val badgeNotifVm: com.pockethub.ui.notifications.NotificationsViewModel = hiltViewModel()
    val unreadCount by badgeNotifVm.unreadCount.collectAsStateWithLifecycle()
    LaunchedEffect(badgeNotifVm) { badgeNotifVm.loadUnreadCountIfNeeded() }

    Scaffold(
        topBar = {
            if (showTopBar) {
                TopAppBar(
                    title = { Text(stringResource(R.string.title_profile), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        // App restructure: notifications live behind the top-right
                        // bell instead of a bottom tab.
                        IconButton(onClick = onNavigateToNotifications) {
                            if (unreadCount > 0) {
                                // Pull the badge left — a wide count ("50"+) anchored at
                                // the icon's top-right corner otherwise clips off-screen.
                                BadgedBox(badge = { Badge(modifier = Modifier.offset(x = (-6).dp)) { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) } }) {
                                    Icon(Icons.Outlined.Notifications, contentDescription = stringResource(R.string.tab_notifications))
                                }
                            } else {
                                Icon(Icons.Outlined.Notifications, contentDescription = stringResource(R.string.tab_notifications))
                            }
                        }
                        IconButton(onClick = { user?.login?.let { onNavigateToUserDetail(it) } }) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.cd_open_in_browser))
                        }
                        IconButton(onClick = onNavigateToSettings) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings))
                        }
                    },
                )
            }
        },
        paintBackdrop = showTopBar,
        contentWindowInsets = if (showTopBar) WindowInsets.navigationBars else WindowInsets(0, 0, 0, 0),
    ) { padding ->
        com.pockethub.ui.components.RefreshContainer(
            isRefreshing = isRefreshing,
            onRefresh = { vm.refresh() },
            modifier = modifier.padding(padding),
        ) {
            // The workbench can grow to its own bounded scroll area; the page
            // itself also scrolls so quick access remains reachable below it.
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { ProfileHeader(user, activeAccount) }
                item {
                    StatsRow(
                        user,
                        starredTotal,
                        onFollowersClick = { followSheetTab = 0 },
                        onFollowingClick = { followSheetTab = 1 },
                        onReposClick = { onNavigateToReposTab(ReposTab.MINE) },
                        onStarredClick = { onNavigateToReposTab(ReposTab.STARRED) },
                    )
                }
                item {
                    WorkListCard(
                        tab = workTab,
                        onSwitchTab = vm::switchWorkTab,
                        items = workItems,
                        isLoading = isLoadingWork,
                        error = workError,
                        onRetry = vm::refreshWorkList,
                        onOpenIssue = onNavigateToIssue,
                        onOpenPR = onNavigateToPR,
                    )
                }
                item {
                    QuickAccessCard(
                        onDownloads = onNavigateToDownloads,
                        onOfflineRepos = onNavigateToOfflineRepos,
                        onHistory = onNavigateToHistory,
                        onSettings = onNavigateToSettings,
                    )
                }
                item { AdditionalInfo(user) }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    // Load the lists lazily when the sheet opens.
    LaunchedEffect(followSheetTab) {
        if (followSheetTab >= 0) vm.loadFollowLists()
    }

    // Followers / following sheet — identical content to the user-detail one.
    if (followSheetTab >= 0) {
        ModalBottomSheet(
            onDismissRequest = { followSheetTab = -1 },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            com.pockethub.ui.user.FollowListSheet(
                selectedTab = followSheetTab,
                onTabChange = { followSheetTab = it },
                followers = followers,
                following = followingList,
                isLoading = isLoadingFollowLists,
                failed = followListsFailed,
                permissionDenied = followListsPermission,
                onRetry = { vm.loadFollowLists() },
                onUserClick = { userLogin ->
                    followSheetTab = -1
                    onNavigateToUserDetail(userLogin)
                },
            )
        }
    }
}

/**
 * Quick-access card — settings-style text rows for the utilities that used to
 * be profile top-bar icons (downloads / history / settings) plus the offline
 * repos entry that used to live in Settings. Same visual language as the
 * Settings page: SectionHeader + PhCard + ListItem rows.
 */
@Composable
private fun QuickAccessCard(
    onDownloads: () -> Unit,
    onOfflineRepos: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
) {
    val stops = com.pockethub.ui.components.spectrumStops()
    val entries = listOf(
        Triple(Icons.Outlined.Download, stringResource(R.string.download_screen_title), onDownloads),
        Triple(Icons.Outlined.FolderZip, stringResource(R.string.offline_repos), onOfflineRepos),
        Triple(Icons.Outlined.History, stringResource(R.string.browse_history), onHistory),
        Triple(Icons.Outlined.Settings, stringResource(R.string.settings), onSettings),
    )
    Column(Modifier.fillMaxWidth()) {
        com.pockethub.ui.components.SectionHeader(stringResource(R.string.profile_quick_entries))
        com.pockethub.ui.components.PhCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            cornerRadius = 26.dp,
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.chunked(2).forEachIndexed { rowIndex, row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEachIndexed { colIndex, (icon, label, action) ->
                            val accent = stops[(rowIndex * 2 + colIndex) % stops.size]
                            com.pockethub.ui.components.QuickTile(
                                icon = icon,
                                label = label,
                                accent = accent,
                                modifier = Modifier.weight(1f),
                                onClick = action,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(user: User?, activeAccount: AccountEntity?) {
    val stops = com.pockethub.ui.components.spectrumStops()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        com.pockethub.ui.components.PhCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 28.dp,
            container = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Avatar ring: a spectrum halo around the photo.
                Box(
                    Modifier
                        .size(108.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(stops[0], stops[1], stops[2], stops[0])
                            )
                        )
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    PhAsyncImage(
                        model = user?.avatarUrl ?: activeAccount?.avatarUrl,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .size(98.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
                Spacer(Modifier.height(16.dp))
                val displayName = user?.name?.takeIf { it.isNotBlank() }
                    ?: activeAccount?.name?.takeIf { it.isNotBlank() }
                val displayLogin = (user?.login ?: activeAccount?.login)?.takeIf { it.isNotBlank() }
                if (displayName != null) {
                    Text(
                        displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                    )
                }
                if (displayLogin != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "@$displayLogin",
                        style = MaterialTheme.typography.bodyMedium,
                        color = stops[1],
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (displayName == null && displayLogin == null) {
                    Text(
                        stringResource(R.string.profile_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                user?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsRow(
    user: User?,
    starredTotal: Int,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    onReposClick: () -> Unit,
    onStarredClick: () -> Unit,
) {
    com.pockethub.ui.components.PhCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        cornerRadius = 26.dp,
        container = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatPill(stringResource(R.string.followers), user?.followers ?: 0, onClick = onFollowersClick)
            StatDivider()
            StatPill(stringResource(R.string.following), user?.following ?: 0, onClick = onFollowingClick)
            StatDivider()
            StatPill(
                stringResource(R.string.repos),
                (user?.publicRepos ?: 0) + (user?.totalPrivateRepos ?: 0),
                onClick = onReposClick,
            )
            StatDivider()
            StatPill(stringResource(R.string.starred), starredTotal, onClick = onStarredClick)
        }
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(30.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    )
}

@Composable
private fun StatPill(label: String, count: Int, onClick: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "stat_scale",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        com.pockethub.ui.components.AnimatedCount(
            value = count,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AdditionalInfo(user: User?) {
    val rows: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, String>> = buildList {
        user?.company?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.Apartment, stringResource(R.string.company), it)) }
        user?.location?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.LocationOn, stringResource(R.string.location), it)) }
        user?.blog?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.Public, stringResource(R.string.website), it)) }
        user?.email?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.Email, stringResource(R.string.email), it)) }
    }
    if (rows.isEmpty()) return
    com.pockethub.ui.components.PhCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        cornerRadius = 24.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { (icon, label, value) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

/**
 * Work-list board — items that need this user's attention, sourced from
 * /search/issues aggregated by qualifier (Assigned / Mentioned / Created / Involved).
 *
 * Lives at the top of the Profile screen because the most frequent "open the app"
 * intent is "what's on me right now", not "let me browse my repos".
 */
@Composable
private fun WorkListCard(
    tab: com.pockethub.ui.profile.ProfileViewModel.WorkTab,
    onSwitchTab: (com.pockethub.ui.profile.ProfileViewModel.WorkTab) -> Unit,
    items: List<com.pockethub.data.model.Issue>,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpenIssue: (String, String, Int) -> Unit,
    onOpenPR: (String, String, Int) -> Unit,
) {
    com.pockethub.ui.components.PhCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        cornerRadius = 26.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Inbox,
                    null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.work_list_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                com.pockethub.ui.profile.ProfileViewModel.WorkTab.entries.forEach { t ->
                    com.pockethub.ui.components.SpectrumChip(
                        label = workTabLabel(t),
                        selected = tab == t,
                        onClick = { onSwitchTab(t) },
                    )
                }
            }

            when {
                isLoading -> Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.pockethub.ui.components.SkeletonBox(Modifier.size(36.dp), shape = androidx.compose.foundation.shape.CircleShape)
                            Spacer(Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.pockethub.ui.components.SkeletonBox(Modifier.fillMaxWidth(0.5f).height(13.dp))
                                com.pockethub.ui.components.SkeletonBox(Modifier.fillMaxWidth(0.8f).height(10.dp))
                            }
                        }
                    }
                }
                error != null -> Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
                items.isEmpty() -> Text(
                    stringResource(R.string.work_list_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp),
                )
                else -> Column(
                    Modifier
                        .fillMaxWidth()
                        // Keep a busy workbench bounded and independently scrollable.
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items.forEach { issue ->
                        WorkListRow(
                            issue = issue,
                            onClick = {
                                // GitHub no longer returns the repository object in
                                // /search/issues — resolve owner/repo through the same
                                // fallback chain as Search (repository → repository_url
                                // → html_url). A bare `issue.repository` click silently
                                // does nothing on every result today.
                                val (owner, name) = issueOwnerRepo(issue) ?: return@WorkListRow
                                if (issue.pullRequest != null) onOpenPR(owner, name, issue.number)
                                else onOpenIssue(owner, name, issue.number)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkListRow(issue: com.pockethub.data.model.Issue, onClick: () -> Unit) {
    val isPr = issue.pullRequest != null
    // Search results carry no repository object — derive "owner/repo" from
    // repository_url / html_url so the context line stays visible.
    val repoFullName = issueOwnerRepo(issue)?.let { (o, n) -> "$o/$n" }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            if (isPr) Icons.Outlined.Merge else Icons.Outlined.ErrorOutline,
            null,
            modifier = Modifier.size(16.dp),
            tint = if (isPr) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                issue.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (repoFullName != null) {
                Text(
                    repoFullName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            "#${issue.number}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun workTabLabel(tab: com.pockethub.ui.profile.ProfileViewModel.WorkTab): String = when (tab) {
    com.pockethub.ui.profile.ProfileViewModel.WorkTab.ASSIGNED -> stringResource(R.string.work_tab_assigned)
    com.pockethub.ui.profile.ProfileViewModel.WorkTab.MENTIONED -> stringResource(R.string.work_tab_mentioned)
    com.pockethub.ui.profile.ProfileViewModel.WorkTab.CREATED -> stringResource(R.string.work_tab_created)
    com.pockethub.ui.profile.ProfileViewModel.WorkTab.INVOLVED -> stringResource(R.string.work_tab_involved)
}
