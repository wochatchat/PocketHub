package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.model.FeedEvent
import com.pockethub.data.model.Repository
import com.pockethub.data.model.User
import com.pockethub.ui.components.ActivityCard
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.LoginReason
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberGuestGuard
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.user.FollowListSheet
import com.pockethub.ui.user.UserDetailViewModel

/**
 * Curated user profile (Ink & Stone notebook page / Jewel Serif Night
 * portrait). Data, follow logic, toast messages and the followers sheet are
 * the same as the legacy screen — only the shell is re-drawn.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuratedUserDetailScreen(
    login: String,
    initialFollowTab: Int = -1,
    look: StyleLook,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToCommit: (String, String, String) -> Unit,
    onBack: () -> Unit,
    vm: UserDetailViewModel = hiltViewModel(),
) {
    val user by vm.user.collectAsStateWithLifecycle()
    val repos by vm.repos.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val isFollowing by vm.isFollowing.collectAsStateWithLifecycle()
    val isSelf by vm.isSelf.collectAsStateWithLifecycle()
    val isOrganization by vm.isOrganization.collectAsStateWithLifecycle()
    val followActionMessage by vm.followMessage.collectAsStateWithLifecycle()
    val followListsFailed by vm.followListsFailed.collectAsStateWithLifecycle()
    val followListsError by vm.followListsError.collectAsStateWithLifecycle()
    val followListsPermission by vm.followListsPermission.collectAsStateWithLifecycle()
    val followActionInProgress by vm.followActionInProgress.collectAsStateWithLifecycle()
    val followers by vm.followers.collectAsStateWithLifecycle()
    val followingList by vm.followingList.collectAsStateWithLifecycle()
    val isLoadingFollowLists by vm.isLoadingFollowLists.collectAsStateWithLifecycle()
    val isLoadingEvents by vm.isLoadingEvents.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pal = look.palette

    var followSheetTab by remember { mutableIntStateOf(initialFollowTab) }
    var sectionTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(login) { vm.loadUser(login) }
    LaunchedEffect(followActionMessage) {
        followActionMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            vm.consumeFollowMessage()
        }
    }
    LaunchedEffect(followSheetTab) { if (followSheetTab >= 0) vm.loadFollowLists() }
    LaunchedEffect(sectionTab, login, user?.login) { if (sectionTab == 1 && user != null) vm.loadEventsIfNeeded() }

    val openBrowser: () -> Unit = {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/$login")))
    }

    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        when {
            isLoading && user == null -> CircularProgressIndicator(
                color = pal.ink,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(28.dp),
            )
            user == null && error != null -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    stringResource(R.string.loading_failed),
                    style = TextStyle(
                        fontFamily = if (look.spec == StyleSpec.JewelSerifNight) PlayfairFamily else LexendFamily,
                        fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = pal.ink,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Text(error ?: "", style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary), textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                CuratedPillButton(look, stringResource(R.string.action_retry), filled = true) { vm.refresh() }
            }
            else -> CuratedUserBody(
                look = look,
                login = login,
                user = user,
                repos = repos,
                events = events,
                isLoading = isLoading,
                isLoadingEvents = isLoadingEvents,
                isSelf = isSelf,
                isOrganization = isOrganization,
                isFollowing = isFollowing,
                followInProgress = followActionInProgress,
                sectionTab = sectionTab,
                onSectionTab = { sectionTab = it },
                onBack = onBack,
                onOpenBrowser = openBrowser,
                onRetry = { vm.refresh() },
                onFollowersClick = { followSheetTab = 0 },
                onFollowingClick = { followSheetTab = 1 },
                onToggleFollow = onToggleFollow,
                onNavigateToRepo = onNavigateToRepo,
                onNavigateToIssue = onNavigateToIssue,
                onNavigateToPR = onNavigateToPR,
                onNavigateToCommit = onNavigateToCommit,
            )
        }
    }

    if (followSheetTab >= 0) {
        CuratedSheet(look, onDismiss = { followSheetTab = -1 }) {
            CuratedSheetTitle(look, "@$login")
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
                    if (!userLogin.equals(login, ignoreCase = true)) onNavigateToUser(userLogin)
                },
            )
        }
    }
}

// ── Body ─────────────────────────────────────────────────────────────────────

@Composable
private fun CuratedUserBody(
    look: StyleLook,
    login: String,
    user: User?,
    repos: List<Repository>,
    events: List<FeedEvent>,
    isLoading: Boolean,
    isLoadingEvents: Boolean,
    isSelf: Boolean,
    isOrganization: Boolean,
    isFollowing: Boolean,
    followInProgress: Boolean,
    sectionTab: Int,
    onSectionTab: (Int) -> Unit,
    onBack: () -> Unit,
    onOpenBrowser: () -> Unit,
    onRetry: () -> Unit,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    onToggleFollow: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToCommit: (String, String, String) -> Unit,
) {
    val palette = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val view = LocalView.current
    val margin = look.metrics.margin
    val isRefreshing = isLoading && user != null
    val guard = rememberGuestGuard()

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(if (jewel) 12.dp else 0.dp),
    ) {
        item(key = "user_topbar") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CuratedCircleIcon(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) { Haptics.tick(view); onBack() }
                Spacer(Modifier.width(12.dp))
                Eyebrow(if (jewel) "pockethub · portrait" else "pockethub · notebook", palette.secondary)
                Spacer(Modifier.weight(1f))
                CuratedCircleIcon(look, Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.cd_open_in_browser), filled = jewel) { Haptics.tick(view); onOpenBrowser() }
            }
        }

        val onToggle: () -> Unit = { guard(LoginReason.FOLLOW) { onToggleFollow() } }
        when (look.spec) {
            StyleSpec.InkStone -> InkUserHead(look, user, login, isOrganization, isSelf, isFollowing, followInProgress, onFollowersClick, onFollowingClick, onToggleFollow = onToggle)
            StyleSpec.JewelSerifNight -> JewelUserHead(look, user, login, isOrganization, isSelf, isFollowing, followInProgress, onFollowersClick, onFollowingClick, onToggleFollow = onToggle)
        }

        item(key = "user_section_tabs") {
            Column(Modifier.padding(horizontal = margin).padding(top = if (jewel) 8.dp else 16.dp)) {
                CuratedSegmentedPill(
                    look = look,
                    items = listOf(R.string.user_repos_chip, R.string.user_activity_chip),
                    selectedIndex = sectionTab,
                    onSelect = { Haptics.tick(view); onSectionTab(it) },
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        if (isRefreshing) {
            item(key = "user_refresh") {
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = look.palette.ink, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (sectionTab == 0) {
            if (repos.isEmpty() && !isLoading) {
                item(key = "user_repos_empty") { CuratedEmptyLine(look, stringResource(R.string.user_no_repos)) }
            } else {
                itemsIndexed(repos, key = { idx, r -> "user_repo_${r.id}_$idx" }) { idx, repo ->
                    when (look.spec) {
                        StyleSpec.InkStone -> InkUserRepoRow(look, repo, idx) {
                            Haptics.tick(view); onNavigateToRepo(repo.owner.login, repo.name)
                        }
                        StyleSpec.JewelSerifNight -> JewelUserRepoCard(look, repo, idx) {
                            Haptics.tick(view); onNavigateToRepo(repo.owner.login, repo.name)
                        }
                    }
                }
            }
        } else {
            if (events.isEmpty() && !isLoadingEvents) {
                item(key = "user_events_empty") { CuratedEmptyLine(look, stringResource(R.string.user_no_activity)) }
            } else if (isLoadingEvents && events.isEmpty()) {
                item(key = "user_events_loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = look.palette.ink, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                }
            } else {
                items(events, key = { it.id }) { ev ->
                    Box(Modifier.padding(horizontal = margin, vertical = 4.dp)) {
                        ActivityCard(
                            event = ev,
                            onNavigateToRepo = { full ->
                                val parts = full.split("/", limit = 2)
                                if (parts.size == 2 && parts[1].isNotEmpty()) onNavigateToRepo(parts[0], parts[1])
                            },
                            onNavigateToIssue = onNavigateToIssue,
                            onNavigateToPR = onNavigateToPR,
                            onNavigateToCommit = onNavigateToCommit,
                        )
                    }
                }
            }
        }

        item(key = "user_footer") {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (jewel) "— end of the portrait —" else "— that's the whole page —",
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontSize = 13.sp,
                        color = palette.tertiary,
                    ),
                )
            }
        }
    }
}

// ── Ink & Stone header ───────────────────────────────────────────────────────

@Composable
private fun InkUserHead(
    look: StyleLook,
    user: User?,
    login: String,
    isOrganization: Boolean,
    isSelf: Boolean,
    isFollowing: Boolean,
    followInProgress: Boolean,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(user, 72.dp, RoundedCornerShape(20.dp), pal.well, pal.ink)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    user?.name?.takeIf { it.isNotBlank() } ?: user?.login ?: login,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = LexendFamily, fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp, lineHeight = 29.sp, letterSpacing = (-0.7).sp, color = pal.ink,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "@${user?.login ?: login}",
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
                    )
                    if (isOrganization) {
                        Spacer(Modifier.width(8.dp))
                        CuratedTag(look, stringResource(R.string.user_type_organization), pal.well, pal.secondary)
                    }
                }
            }
        }
        user?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
            Spacer(Modifier.height(12.dp))
            Text(
                bio,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.secondary),
            )
        }
        if (!isSelf && user != null) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedPillButton(
                    look,
                    label = stringResource(if (isFollowing) R.string.action_unfollow else R.string.action_follow),
                    filled = !isFollowing,
                    loading = followInProgress,
                    modifier = Modifier.weight(1f),
                    onClick = { guard(LoginReason.FOLLOW) { onToggleFollow() } },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        // One plate with three ledger cells, mirroring the repos tab tab.
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile)).background(pal.plate)
                .padding(vertical = 14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                InkStatCell(curatedCount((user?.followers ?: 0).toLong()), stringResource(R.string.curated_profile_stat_followers), pal, Modifier.weight(1f)) { onFollowersClick() }
                if (!isOrganization) {
                    InkStatCell(curatedCount((user?.following ?: 0).toLong()), stringResource(R.string.curated_profile_stat_following), pal, Modifier.weight(1f)) { onFollowingClick() }
                }
                InkStatCell(curatedCount((user?.publicRepos ?: 0).toLong() + (user?.totalPrivateRepos ?: 0).toLong()), stringResource(R.string.curated_profile_stat_repos), pal, Modifier.weight(1f))
            }
        }
        UserMetaBlock(look, user, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun InkStatCell(
    value: String,
    label: String,
    pal: com.pockethub.ui.theme.StylePalette,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = (if (onClick != null) modifier.clickable(onClick = onClick) else modifier).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = pal.ink, fontFeatureSettings = "tnum"),
        )
        Text(
            label,
            maxLines = 1,
            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary),
        )
    }
}

// ── Jewel Serif Night header ─────────────────────────────────────────────────

@Composable
private fun JewelUserHead(
    look: StyleLook,
    user: User?,
    login: String,
    isOrganization: Boolean,
    isSelf: Boolean,
    isFollowing: Boolean,
    followInProgress: Boolean,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    val pal = look.palette
    val margin = look.metrics.margin
    Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
        Spacer(Modifier.height(14.dp))
        // Editorial headline: "@login" in the accent hue, mirroring the explore masthead.
        JewelHeadline("@", user?.login ?: login, pal.accent, pal.secondary, size = 30)
        Spacer(Modifier.height(18.dp))
        // Jewel tile — hue derived from the login so each person owns a stone.
        val hue = JewelTones[(login.hashCode() and 0x7fffffff) % JewelTones.size]
        Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.hero)).background(hue)
                    .padding(20.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(user, 64.dp, CircleShape, Color.White.copy(alpha = 0.16f), Color.White)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                user?.name?.takeIf { it.isNotBlank() } ?: user?.login ?: login,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 29.sp, color = Color.White),
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "@${user?.login ?: login}",
                                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f)),
                                )
                                if (isOrganization) {
                                    Spacer(Modifier.width(8.dp))
                                    CuratedTag(look, stringResource(R.string.user_type_organization), Color.White.copy(alpha = 0.18f), Color.White)
                                }
                            }
                        }
                    }
                    user?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                        Spacer(Modifier.height(14.dp))
                        Text(
                            bio,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = PlayfairFamily, fontSize = 15.sp, lineHeight = 21.sp, color = Color.White.copy(alpha = 0.88f)),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        JewelStatCell(curatedCount((user?.followers ?: 0).toLong()), stringResource(R.string.curated_profile_stat_followers), Modifier.weight(1f)) { onFollowersClick() }
                        if (!isOrganization) {
                            JewelStatCell(curatedCount((user?.following ?: 0).toLong()), stringResource(R.string.curated_profile_stat_following), Modifier.weight(1f)) { onFollowingClick() }
                        }
                        JewelStatCell(curatedCount((user?.publicRepos ?: 0).toLong() + (user?.totalPrivateRepos ?: 0).toLong()), stringResource(R.string.curated_profile_stat_repos), Modifier.weight(1f))
                    }
                }
            }
            if (look.blobs.isNotEmpty()) {
                CornerBlob(
                    style = look.blobs[(login.hashCode() and 0x7fffffff) % look.blobs.size],
                    size = 40.dp,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .graphicsLayer { translationX = 10.dp.toPx(); translationY = (-12).dp.toPx() },
                )
            }
        }
        if (!isSelf && user != null) {
            Spacer(Modifier.height(14.dp))
            CuratedPillButton(
                look,
                label = stringResource(if (isFollowing) R.string.action_unfollow else R.string.action_follow),
                filled = true,
                loading = followInProgress,
                modifier = Modifier.fillMaxWidth(),
                onClick = { guard(LoginReason.FOLLOW) { onToggleFollow() } },
            )
        }
        UserMetaBlock(look, user, Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun JewelStatCell(value: String, label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier = (if (onClick != null) modifier.clickable(onClick = onClick) else modifier).padding(vertical = 2.dp),
    ) {
        Text(
            value,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Color.White, fontFeatureSettings = "tnum"),
        )
        Text(
            label,
            maxLines = 1,
            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f)),
        )
    }
}

/** Company / location / website / email — rendered as a quiet meta block in both looks. */
@Composable
private fun UserMetaBlock(look: StyleLook, user: User?, modifier: Modifier = Modifier) {
    val pal = look.palette
    val rows: List<Pair<ImageVector, String>> = buildList {
        user?.company?.takeIf { it.isNotBlank() }?.let { add(Icons.Outlined.Apartment to it) }
        user?.location?.takeIf { it.isNotBlank() }?.let { add(Icons.Outlined.LocationOn to it) }
        user?.blog?.takeIf { it.isNotBlank() }?.let { add(Icons.Outlined.Public to it) }
        user?.email?.takeIf { it.isNotBlank() }?.let { add(Icons.Outlined.Email to it) }
    }
    if (rows.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { (icon, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = pal.tertiary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    value,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
                )
            }
        }
    }
}

// ── Repo list (user's repositories) ──────────────────────────────────────────

@Composable
private fun InkUserRepoRow(look: StyleLook, repo: Repository, rank: Int, onClick: () -> Unit) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile)).background(pal.plate)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                (rank + 1).toString().padStart(2, '0'),
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = pal.tertiary),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    repo.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = (-0.2).sp, color = pal.ink),
                )
                if (!repo.description.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        repo.description,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, lineHeight = 18.sp, color = pal.secondary),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repo.language?.let { lang ->
                        Box(
                            Modifier.size(7.dp).clip(CircleShape).background(
                                com.pockethub.ui.components.parseColorHex(repo.languageColor)
                                    ?: com.pockethub.ui.components.languageColorHex(lang)?.let { com.pockethub.ui.components.parseColorHex(it) }
                                    ?: pal.tertiary,
                            ),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(lang, style = TextStyle(fontFamily = LexendFamily, fontSize = 11.5.sp, color = pal.secondary))
                        Spacer(Modifier.width(12.dp))
                    }
                    Icon(Icons.Outlined.Star, contentDescription = null, tint = InkStarInk, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        curatedCount(repo.stars.toLong()),
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = InkStarInk, fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Outlined.CallSplit, contentDescription = null, tint = InkForkInk, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        curatedCount(repo.forks.toLong()),
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = InkForkInk, fontFeatureSettings = "tnum"),
                    )
                    if (repo.private) {
                        Spacer(Modifier.width(10.dp))
                        MonoLabel("private", pal.tertiary, size = 10)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun JewelUserRepoCard(look: StyleLook, repo: Repository, index: Int, onClick: () -> Unit) {
    val pal = look.palette
    val tone = JewelTones[index % JewelTones.size]
    val blob = look.blobs[index % look.blobs.size]
    Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp).padding(top = 10.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile)).background(tone)
                .clickable(onClick = onClick)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    repo.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = Color.White),
                    modifier = Modifier.weight(1f).padding(end = 36.dp),
                )
                if (repo.private) {
                    Text("private", style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)))
                }
            }
            if (!repo.description.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    repo.description,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = PlayfairFamily, fontSize = 14.5.sp, lineHeight = 20.sp, color = Color.White.copy(alpha = 0.86f)),
                    modifier = Modifier.padding(end = 36.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                repo.language?.let { lang ->
                    Box(
                        Modifier.size(8.dp).clip(CircleShape).background(
                            com.pockethub.ui.components.parseColorHex(repo.languageColor)
                                ?: com.pockethub.ui.components.languageColorHex(lang)?.let { com.pockethub.ui.components.parseColorHex(it) }
                                ?: Color.White.copy(alpha = 0.6f),
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(lang, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = Color.White.copy(alpha = 0.86f)))
                    Spacer(Modifier.width(14.dp))
                }
                Icon(Icons.Outlined.Star, contentDescription = null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(curatedCount(repo.stars.toLong()), style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Color.White.copy(alpha = 0.86f), fontFeatureSettings = "tnum"))
                Spacer(Modifier.width(14.dp))
                Icon(Icons.Outlined.CallSplit, contentDescription = null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(curatedCount(repo.forks.toLong()), style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Color.White.copy(alpha = 0.86f), fontFeatureSettings = "tnum"))
            }
        }
        CornerBlob(
            style = blob,
            size = 34.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 0.dp).graphicsLayer { translationX = 9.dp.toPx(); translationY = (-11).dp.toPx() },
        )
    }
}

// ── Shared bits ──────────────────────────────────────────────────────────────

private val JewelTones = listOf(
    Color(0xFF0F4A47), // teal
    Color(0xFF6B4FA3), // violet
    Color(0xFF7A3858), // plum
    Color(0xFF0B294A), // navy
)

private val InkStarInk = Color(0xFF111111)
private val InkForkInk = Color(0xFF5F6368)

@Composable
private fun UserAvatar(user: User?, size: Dp, shape: androidx.compose.ui.graphics.Shape, bg: Color, ink: Color) {
    val url = user?.avatarUrl
    Box(Modifier.size(size).clip(shape).background(bg), contentAlignment = Alignment.Center) {
        if (!url.isNullOrBlank()) {
            PhAsyncImage(
                model = url,
                contentDescription = user?.login,
                modifier = Modifier.size(size).clip(shape),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                (user?.login?.firstOrNull() ?: '·').uppercase(),
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = ink),
            )
        }
    }
}

/** 38dp round icon button: Ink = well fill, Jewel = hairline ring (or white fill when [filled]). */
@Composable
private fun CuratedCircleIcon(
    look: StyleLook,
    icon: ImageVector,
    description: String,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val bg = when {
        filled && jewel -> pal.inverted
        jewel -> Color.Transparent
        else -> pal.well
    }
    val tint = if (filled && jewel) pal.onInverted else pal.ink
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .then(if (jewel && !filled) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .size(38.dp).clip(shape).background(bg, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** Curved-look filled pill with optional inline spinner while a follow request is in flight. */
@Composable
private fun CuratedPillButton(
    look: StyleLook,
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = when {
        filled -> pal.inverted
        jewel -> Color.Transparent
        else -> pal.plate
    }
    val fg = if (filled) pal.onInverted else pal.ink
    val view = LocalView.current
    Row(
        modifier
            .then(if (jewel && !filled) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clip(shape).background(bg, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !loading,
                onClick = { Haptics.tick(view); onClick() },
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(color = fg, strokeWidth = 1.5.dp, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.SemiBold,
                fontSize = 14.sp,
                color = fg.copy(alpha = if (loading) 0.6f else 1f),
            ),
            maxLines = 1,
        )
    }
}

/** Segmented tab: Ink = well track + black capsule; Jewel = white capsule + black selected. */
@Composable
private fun CuratedSegmentedPill(
    look: StyleLook,
    items: List<Int>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val track = if (jewel) pal.inverted else pal.well
    val shape = RoundedCornerShape(look.shape.pill)
    Row(Modifier.fillMaxWidth().clip(shape).background(track).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { index, labelRes ->
            val selected = index == selectedIndex
            val selectedBg = if (jewel) Color.Black else pal.inverted
            val textColor = when {
                jewel && selected -> Color.White
                jewel -> Color.Black
                selected -> pal.onInverted
                else -> pal.secondary
            }
            Box(
                Modifier.weight(1f).clip(shape)
                    .background(if (selected) selectedBg else Color.Transparent, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(labelRes),
                    maxLines = 1,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = textColor,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CuratedTag(look: StyleLook, text: String, bg: Color, fg: Color) {
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        Modifier.clip(RoundedCornerShape(look.shape.pill)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            maxLines = 1,
            style = TextStyle(
                fontFamily = if (jewel) LexendFamily else LexendFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.5.sp,
                color = fg,
            ),
        )
    }
}

@Composable
private fun CuratedEmptyLine(look: StyleLook, text: String) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Text(
        text,
        style = TextStyle(
            fontFamily = if (jewel) PlayfairFamily else LexendFamily,
            fontSize = if (jewel) 16.sp else 13.sp,
            color = pal.secondary,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin + 4.dp, vertical = 18.dp),
    )
}
