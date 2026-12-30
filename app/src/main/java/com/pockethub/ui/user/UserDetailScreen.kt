package com.pockethub.ui.user

import com.pockethub.R

import androidx.compose.ui.res.stringResource

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.data.model.FeedEvent
import com.pockethub.data.model.Repository
import com.pockethub.data.model.User
import com.pockethub.ui.components.PhAsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserDetailScreen(
    login: String,
    initialFollowTab: Int = -1,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    onNavigateToIssue: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToPR: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToCommit: (String, String, String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    vm: UserDetailViewModel = hiltViewModel(),
) {
    val curatedLook = com.pockethub.ui.theme.currentStyleLook()
    if (curatedLook != null) {
        com.pockethub.ui.curated.CuratedUserDetailScreen(
            login = login,
            initialFollowTab = initialFollowTab,
            look = curatedLook,
            onNavigateToRepo = onNavigateToRepo,
            onNavigateToUser = onNavigateToUser,
            onNavigateToIssue = onNavigateToIssue,
            onNavigateToPR = onNavigateToPR,
            onNavigateToCommit = onNavigateToCommit,
            onBack = onBack,
            vm = vm,
        )
        return
    }
    val user by vm.user.collectAsStateWithLifecycle()
    val repos by vm.repos.collectAsStateWithLifecycle()
    // Belt-and-suspenders scroll restore (see ProfileScreen).
    val listState = com.pockethub.ui.components.rememberRestorableListState(contentReady = user != null)
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val isFollowing by vm.isFollowing.collectAsStateWithLifecycle()
    val isSelf by vm.isSelf.collectAsStateWithLifecycle()
    val isGuest by vm.isGuest.collectAsStateWithLifecycle()
    val guard = com.pockethub.ui.components.rememberGuestGuard()
    val isOrganization by vm.isOrganization.collectAsStateWithLifecycle()
    val followActionMessage by vm.followMessage.collectAsStateWithLifecycle()
    val followListsFailed by vm.followListsFailed.collectAsStateWithLifecycle()
    val followListsError by vm.followListsError.collectAsStateWithLifecycle()
    val followListsPermission by vm.followListsPermission.collectAsStateWithLifecycle()
    val followActionInProgress by vm.followActionInProgress.collectAsStateWithLifecycle()
    val followers by vm.followers.collectAsStateWithLifecycle()
    val followingList by vm.followingList.collectAsStateWithLifecycle()
    val isLoadingFollowLists by vm.isLoadingFollowLists.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Which follow list to show in the bottom sheet: 0 = followers, 1 = following, -1 = hidden.
    var followSheetTab by remember { mutableIntStateOf(initialFollowTab) }

    LaunchedEffect(login) { vm.loadUser(login) }

    // Follow / follow-list failures were previously swallowed silently, which
    // read as "the follow button is broken" on flaky networks. Show a toast.
    LaunchedEffect(followActionMessage) {
        followActionMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            vm.consumeFollowMessage()
        }
    }

    // Load follow lists lazily when the sheet opens.
    LaunchedEffect(followSheetTab) {
        if (followSheetTab >= 0) vm.loadFollowLists()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("@$login", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                actions = {
                    IconButton(onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$login"))
                        context.startActivity(intent)
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.cd_open_in_browser))
                    }
                },
            )
        },
    ) { padding ->
        if (isLoading && user == null) {
            com.pockethub.ui.components.SkeletonList(Modifier.padding(padding).fillMaxSize(), rows = 8, topPadding = 8.dp)
            return@Scaffold
        }

        if (user == null && error != null) {
            Column(
                Modifier.padding(padding).fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.loading_failed), style = MaterialTheme.typography.titleMedium)
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.refresh() }) { Text(stringResource(R.string.action_retry)) }
            }
            return@Scaffold
        }

        val events by vm.events.collectAsStateWithLifecycle()
        val isLoadingEvents by vm.isLoadingEvents.collectAsStateWithLifecycle()
    // rememberSaveable: survives navigate-away/back (see ProfileScreen).
    var sectionTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(sectionTab, login, user?.login) {
        if (sectionTab == 1 && user != null) vm.loadEventsIfNeeded()
    }

        com.pockethub.ui.components.RefreshContainer(
            isRefreshing = isLoading,
            onRefresh = { vm.refresh() },
            modifier = Modifier.padding(padding),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Profile header card
            item {
                UserHeader(
                    user = user,
                    isSelf = isSelf,
                    isOrganization = isOrganization,
                    isFollowing = isFollowing,
                    followInProgress = followActionInProgress,
                    onToggleFollow = { guard(com.pockethub.ui.components.LoginReason.FOLLOW) { vm.toggleFollow() } },
                )
            }

            // Stats row — followers / following tap through to the list sheet.
            item {
                UserStatsRow(
                    user = user,
                    isOrganization = isOrganization,
                    onFollowersClick = { followSheetTab = 0 },
                    onFollowingClick = { followSheetTab = 1 },
                )
            }

            // Additional info
            item { UserAdditionalInfo(user) }

            // Repos / Activity segmented switch
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf(R.string.user_repos_chip, R.string.user_activity_chip).forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = sectionTab == idx,
                                onClick = { sectionTab = idx },
                                shape = SegmentedButtonDefaults.itemShape(idx, 2),
                            ) {
                                Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Icon(
                            if (sectionTab == 0) Icons.Outlined.Folder else Icons.Outlined.Schedule,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (sectionTab == 0) R.string.user_repositories else R.string.user_activity),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Repos list (only shown when the user picks "Repos")
            if (sectionTab == 0) {
                if (repos.isEmpty() && !isLoading) {
                    item {
                        Text(
                            stringResource(R.string.user_no_repos),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else {
                    items(repos, key = { it.id }) { repo ->
                        // Same row as the Repos tab's "my repos" list — one
                        // visual language for repo cards app-wide.
                        com.pockethub.ui.repos.RepositoryRow(
                            repo = repo,
                            onOpen = { onNavigateToRepo(repo.owner.login, repo.name) },
                            onOpenOwner = { onNavigateToUser(repo.owner.login) },
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .animateItem(),
                        )
                    }
                }
            } else {
                // Activity timeline
                if (events.isEmpty() && !isLoadingEvents) {
                    item {
                        Text(
                            stringResource(R.string.user_no_activity),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else if (isLoadingEvents && events.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    items(events, key = { it.id }) { ev ->
                        com.pockethub.ui.components.ActivityCard(
                            event = ev,
                            onNavigateToRepo = { full ->
                                val (o, r) = full.split("/", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                                if (r.isNotEmpty()) onNavigateToRepo(o, r)
                            },
                            onNavigateToIssue = onNavigateToIssue,
                            onNavigateToPR = onNavigateToPR,
                            onNavigateToCommit = onNavigateToCommit,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }

    // Followers / following bottom sheet.
    if (followSheetTab >= 0) {
        ModalBottomSheet(
            onDismissRequest = { followSheetTab = -1 },
            containerColor = com.pockethub.ui.theme.currentStyleLook()?.let { com.pockethub.ui.curated.curatedSheetColor(it) } ?: ModalBottomSheetDefaults.ContainerColor,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            FollowListSheet(
                selectedTab = followSheetTab,
                onTabChange = { followSheetTab = it },
                followers = followers,
                following = followingList,
                isLoading = isLoadingFollowLists,
                failed = followListsFailed,
                errorDetail = followListsError,
                permissionDenied = followListsPermission,
                onRetry = { vm.loadFollowLists() },
                onUserClick = { userLogin ->
                    followSheetTab = -1
                    if (userLogin.equals(login, ignoreCase = true)) {
                        // Tapping yourself in the list just dismisses the sheet.
                    } else {
                        onNavigateToUser(userLogin)
                    }
                },
            )
        }
    }
}

/**
 * Bottom-sheet content: a segmented followers/following switcher and the user list.
 * Shared by UserDetailScreen and ProfileScreen (我页统计 → 本地弹窗，不跳转).
 */
@Composable
internal fun FollowListSheet(
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    followers: List<com.pockethub.data.model.User>,
    following: List<com.pockethub.data.model.User>,
    isLoading: Boolean,
    failed: Boolean = false,
    errorDetail: String? = null,
    permissionDenied: Boolean = false,
    onRetry: () -> Unit = {},
    onUserClick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { onTabChange(0) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text(stringResource(R.string.followers)) },
            )
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { onTabChange(1) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text(stringResource(R.string.following)) },
            )
        }
        Spacer(Modifier.height(12.dp))

        val list = if (selectedTab == 0) followers else following
        when {
            isLoading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            // Distinguish "network failed" from "genuinely empty" — previously a
            // failed load showed the same 还没有粉丝 copy as an empty list.
            failed && list.isEmpty() -> Box(
                Modifier.fillMaxWidth().height(200.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Permission failures (403/404) are NOT a network problem —
                    // say so explicitly instead of the generic network copy.
                    Text(
                        stringResource(
                            if (permissionDenied) R.string.follow_list_permission
                            else R.string.follow_list_load_failed
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    if (!errorDetail.isNullOrBlank()) {
                        Text(
                            errorDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
            }
            list.isEmpty() -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(if (selectedTab == 0) R.string.no_followers else R.string.not_following_anyone),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(list, key = { it.login }) { u ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onUserClick(u.login) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhAsyncImage(model = u.avatarUrl, contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(u.name ?: "@${u.login}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("@${u.login}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun UserHeader(
    user: User?,
    isSelf: Boolean = true,
    isOrganization: Boolean = false,
    isFollowing: Boolean = false,
    followInProgress: Boolean = false,
    onToggleFollow: () -> Unit = {},
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            androidx.compose.ui.graphics.Color.Transparent,
                        )
                    ),
                    shape = RoundedCornerShape(20.dp),
                )
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PhAsyncImage(
                model = user?.avatarUrl,
                contentDescription = null,
                modifier = Modifier.size(88.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                user?.name ?: user?.login ?: "",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "@${user?.login ?: ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Account type badge: organizations look like users otherwise, and
            // org pages have no follow button — make the distinction explicit.
            if (isOrganization) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Apartment,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        stringResource(R.string.user_type_organization),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            user?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                Spacer(Modifier.height(10.dp))
                Text(
                    bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            // Follow / unfollow button — hidden on your own profile. Orgs keep
            // it too: GitHub supports following organizations (PUT + check both
            // verified working), the button just used to fail silently offline.
            if (!isSelf && user != null) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onToggleFollow,
                    enabled = !followInProgress,
                    colors = if (isFollowing) {
                        ButtonDefaults.outlinedButtonColors()
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                ) {
                    if (followInProgress) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        stringResource(if (isFollowing) R.string.action_unfollow else R.string.action_follow),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun UserStatsRow(
    user: User?,
    isOrganization: Boolean = false,
    onFollowersClick: () -> Unit = {},
    onFollowingClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
    ) {
        StatPill(stringResource(R.string.followers), user?.followers ?: 0, onClick = onFollowersClick)
        // Orgs can't follow anyone — the "following" list would be permanently
        // empty, so don't advertise it on organization profiles.
        if (!isOrganization) {
            StatPill(stringResource(R.string.following), user?.following ?: 0, onClick = onFollowingClick)
        }
        StatPill(stringResource(R.string.repos), (user?.publicRepos ?: 0) + (user?.totalPrivateRepos ?: 0))
    }
}

@Composable
private fun StatPill(label: String, count: Int, onClick: (() -> Unit)? = null) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        } else Modifier,
    ) {
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun UserAdditionalInfo(user: User?) {
    val rows: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, String>> = buildList {
        user?.company?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.Apartment, stringResource(R.string.company), it)) }
        user?.location?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.LocationOn, stringResource(R.string.location), it)) }
        user?.blog?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.Public, stringResource(R.string.website), it)) }
        user?.email?.takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Outlined.Email, stringResource(R.string.email), it)) }
    }
    if (rows.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(0.dp),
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
