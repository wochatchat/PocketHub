package com.pockethub.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.pockethub.ui.components.SpectrumScaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.SpectrumBackdrop
import com.pockethub.ui.components.spectrumGradient
import com.pockethub.ui.components.spectrumStops
import com.pockethub.ui.explore.ExploreScreen
import com.pockethub.ui.notifications.NotificationsViewModel
import com.pockethub.ui.repos.ReposScreen
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.theme.LocalDarkTheme

/** Bottom nav item definition. */
private data class BottomNavItem(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val accentIndex: Int,
)

private val BOTTOM_NAV_ITEMS = listOf(
    BottomNavItem(R.string.tab_explore, Icons.AutoMirrored.Outlined.TrendingUp, Icons.AutoMirrored.Outlined.TrendingUp, 0),
    BottomNavItem(R.string.tab_repos, Icons.Outlined.Folder, Icons.Outlined.Folder, 1),
    BottomNavItem(R.string.tab_profile, Icons.Outlined.Person, Icons.Outlined.Person, 2),
)

@Composable
fun HomeScreen(
    onNavigateToSearch: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToFeedSources: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    onNavigateToUserTab: (String, Int) -> Unit = { _, _ -> },
    onNavigateToHistory: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    requestedReposTab: ReposTab? = null,
    onReposTabRequestConsumed: () -> Unit = {},
    onNavigateToOfflineRepos: () -> Unit,
    onNavigateToNotifications: () -> Unit,
) {
    val items = BOTTOM_NAV_ITEMS
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var reposTabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedReposTab) {
        requestedReposTab?.let { tab ->
            reposTabIndex = if (tab == ReposTab.STARRED) 1 else 0
            selectedTab = 1
            onReposTabRequestConsumed()
        }
    }
    // Double-tap the selected Explore tab to force-fetch its active section.
    var lastTabClickAtMillis by rememberSaveable { mutableStateOf(0L) }
    var lastClickedTab by rememberSaveable { mutableIntStateOf(0) }
    var exploreRefreshTrigger by rememberSaveable { mutableIntStateOf(0) }

    val notifVm: NotificationsViewModel = hiltViewModel()
    val unreadCount by notifVm.unreadCount.collectAsStateWithLifecycle()
    LaunchedEffect(notifVm) { notifVm.loadUnreadCountIfNeeded() }

    val dark = LocalDarkTheme.current
    val stops = spectrumStops()

    // Living aurora behind every tab — the app's signature atmosphere.
    SpectrumScaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                HomeTopBar(
                    title = stringResource(items[selectedTab].labelRes),
                    selectedTab = selectedTab,
                    unreadCount = unreadCount,
                    onSearch = { onNavigateToSearch("") },
                    onNotifications = onNavigateToNotifications,
                )
            },
            bottomBar = {
                SpectrumNavBar(
                    items = items,
                    selectedTab = selectedTab,
                    onSelect = { index ->
                        val now = System.currentTimeMillis()
                        if (index == 0 && index == selectedTab &&
                            lastClickedTab == index && now - lastTabClickAtMillis < 400
                        ) {
                            exploreRefreshTrigger++
                            lastTabClickAtMillis = 0L
                        } else if (index != selectedTab) {
                            lastTabClickAtMillis = now
                            lastClickedTab = index
                            selectedTab = index
                        }
                    },
                )
            },
        ) { innerPadding ->
            // The floating nav overlays content, so only the top inset is
            // consumed here; lists keep scrolling behind the glass bar.
            when (selectedTab) {
                0 -> ExploreScreen(
                    modifier = Modifier.padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                    onNavigateToRepo = onNavigateToRepo,
                    onNavigateToUser = onNavigateToUser,
                    onNavigateToFeedSources = onNavigateToFeedSources,
                    refreshTrigger = exploreRefreshTrigger,
                )
                1 -> ReposScreen(
                    modifier = Modifier.padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                    onNavigateToRepo = onNavigateToRepo,
                    onNavigateToUser = onNavigateToUser,
                    initialTab = if (reposTabIndex == 1) ReposTab.STARRED else ReposTab.MINE,
                    onTabChanged = { reposTabIndex = if (it == ReposTab.STARRED) 1 else 0 },
                )
                else -> com.pockethub.ui.profile.ProfileScreen(
                    modifier = Modifier.padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToUserDetail = onNavigateToUser,
                    onNavigateToUser = onNavigateToUserTab,
                    onNavigateToIssue = onNavigateToIssue,
                    onNavigateToPR = onNavigateToPR,
                    onNavigateToReposTab = { tab ->
                        reposTabIndex = if (tab == ReposTab.STARRED) 1 else 0
                        selectedTab = 1
                    },
                    onNavigateToDownloads = onNavigateToDownloads,
                    onNavigateToHistory = onNavigateToHistory,
                    onNavigateToOfflineRepos = onNavigateToOfflineRepos,
                    onNavigateToNotifications = onNavigateToNotifications,
                    onBack = {},
                    showTopBar = false,
                )
            }
        }
}

/** Hero top bar: oversized title with a gradient glyph, glass action pills. */
@Composable
private fun HomeTopBar(
    title: String,
    selectedTab: Int,
    unreadCount: Int,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
) {
    val stops = spectrumStops()
    val dark = LocalDarkTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "POCKETHUB",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                letterSpacing = androidx.compose.ui.unit.TextUnit(2.4f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = FontWeight.Bold,
            )
            AnimatedContent(
                targetState = title,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 2 })
                        .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 3 })
                },
                label = "hero_title",
            ) { t ->
                Text(
                    t,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (selectedTab != 2) {
            GlassActionButton(
                icon = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.action_search),
                onClick = onSearch,
                accent = stops[selectedTab % stops.size],
            )
            Spacer(Modifier.width(10.dp))
        }
        GlassActionButton(
            icon = Icons.Outlined.Notifications,
            contentDescription = stringResource(R.string.tab_notifications),
            onClick = onNotifications,
            accent = stops[2],
            badge = if (unreadCount > 0) if (unreadCount > 99) "99+" else unreadCount.toString() else null,
        )
    }
}

@Composable
private fun GlassActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    accent: Color,
    badge: String? = null,
) {
    val dark = LocalDarkTheme.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = if (dark) 0.30f else 0.18f),
                        accent.copy(alpha = if (dark) 0.10f else 0.06f),
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = if (dark) 0.18f else 0.7f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (badge != null) {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.offset(x = 4.dp, y = (-2).dp),
                    ) { Text(badge) }
                },
            ) {
                Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
            }
        } else {
            Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        }
    }
}

/** Floating glass dock with a gradient pill that springs between tabs. */
@Composable
private fun SpectrumNavBar(
    items: List<BottomNavItem>,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    val stops = spectrumStops()
    val dark = LocalDarkTheme.current
    val view = LocalView.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = navBarBottom + 12.dp)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .graphicsLayer { shadowElevation = 22f; this.shape = shape; clip = false }
                .clip(shape)
                .background(
                    if (dark) Color(0xFF171A34).copy(alpha = 0.94f)
                    else Color.White.copy(alpha = 0.94f)
                )
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.20f else 0.95f),
                            Color.White.copy(alpha = if (dark) 0.04f else 0.4f),
                        )
                    ),
                    shape,
                ),
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val selected = selectedTab == index
                    val interaction = remember { MutableInteractionSource() }
                    val accent = stops[index % stops.size]
                    val tint by animateColorAsState(
                        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(240),
                        label = "nav_tint",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1f else 0.94f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = 420f),
                        label = "nav_scale",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            stops[index % stops.size].copy(alpha = 0.95f),
                                            stops[(index + 1) % stops.size].copy(alpha = 0.9f),
                                        )
                                    )
                                } else {
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                }
                            )
                            .clickable(interactionSource = interaction, indication = null) {
                                Haptics.tick(view)
                                onSelect(index)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = stringResource(item.labelRes),
                                tint = tint,
                                modifier = Modifier.size(22.dp).graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                            )
                            Text(
                                stringResource(item.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
