package com.pockethub.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.R
import com.pockethub.ui.components.HomeAuroraBackdrop
import com.pockethub.ui.explore.ExploreScreen
import com.pockethub.ui.notifications.NotificationsViewModel
import com.pockethub.ui.repos.ReposScreen
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.theme.LocalReduceMotion
import com.pockethub.ui.theme.LocalStyleTokens
import com.pockethub.ui.theme.PhEasing

/** Bottom nav item definition. */
private data class BottomNavItem(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val BOTTOM_NAV_ITEMS = listOf(
    BottomNavItem(R.string.tab_explore, Icons.AutoMirrored.Outlined.TrendingUp, Icons.AutoMirrored.Outlined.TrendingUp),
    BottomNavItem(R.string.tab_repos, Icons.Outlined.Folder, Icons.Outlined.Folder),
    BottomNavItem(R.string.tab_profile, Icons.Outlined.Person, Icons.Outlined.Person),
)

@OptIn(ExperimentalMaterial3Api::class)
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
    // App restructure: notifications are off the bottom bar — the bell moved
    // to the profile tab's top-right corner.
    val items = BOTTOM_NAV_ITEMS
    val reduceMotion = LocalReduceMotion.current
    val tokens = LocalStyleTokens.current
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
    // Bumps whenever a refresh is requested by double-tapping. Screens read it via
    // their refreshTrigger param and react with LaunchedEffect.
    var exploreRefreshTrigger by rememberSaveable { mutableIntStateOf(0) }

    // Notifications badge — the NotificationsViewModel is cheap to pull a single
    // unread-notifications page from; we just need the count for the badge dot.
    val notifVm: NotificationsViewModel = hiltViewModel()
    val unreadCount by notifVm.unreadCount.collectAsStateWithLifecycle()
    LaunchedEffect(selectedTab, notifVm) {
        if (selectedTab == 2) notifVm.loadUnreadCountIfNeeded()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        HomeAuroraBackdrop(selectedTab, Modifier.matchParentSize())
        Scaffold(
            containerColor = Color.Transparent,
        topBar = {
            androidx.compose.material3.TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    // Title crossfades+slides when switching tabs.
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                            } else {
                                (fadeIn(tween(200, easing = PhEasing.Emphasized)) +
                                    slideInVertically(tween(220, easing = PhEasing.Emphasized)) { it / 3 })
                                    .togetherWith(
                                        fadeOut(tween(120, easing = PhEasing.Exit)) +
                                            slideOutVertically(tween(160, easing = PhEasing.Exit)) { -it / 3 }
                                    )
                            }
                        },
                        label = "topbar_title",
                    ) { tab ->
                        Text(stringResource(items[tab].labelRes), style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    when (selectedTab) {
                        0, 1 -> IconButton(onClick = { onNavigateToSearch("") }) {
                            Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.action_search))
                        }
                        // Profile tab: bell (with unread badge) + the three text
                        // entries live in-page now; only the bell stays up here.
                        2 -> IconButton(onClick = onNavigateToNotifications) {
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
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                tonalElevation = 0.dp,
            ) {
                items.forEachIndexed { index, item ->
                    val selected = selectedTab == index
                    val hapticView = androidx.compose.ui.platform.LocalView.current
                    // Selected icon pops with a spring; unselected stays quiet.
                    val iconScale by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (selected && !reduceMotion) 1.12f else 1f,
                        animationSpec = if (reduceMotion) {
                            snap()
                        } else {
                            spring(dampingRatio = tokens.pressDamping, stiffness = tokens.pressStiffness)
                        },
                        label = "nav_icon_scale",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = if (reduceMotion) snap() else tween(200, easing = PhEasing.Emphasized),
                        label = "nav_icon_tint",
                    )
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            val now = System.currentTimeMillis()
                            if (index == 0 && selected && lastClickedTab == index && now - lastTabClickAtMillis < 400) {
                                exploreRefreshTrigger++
                                lastTabClickAtMillis = 0L
                            } else {
                                if (index != selectedTab) {
                                    com.pockethub.ui.components.Haptics.tick(hapticView)
                                }
                                lastTabClickAtMillis = now
                                lastClickedTab = index
                                selectedTab = index
                            }
                        },
                        colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        ),
                        icon = {
                            Icon(
                                if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = stringResource(item.labelRes),
                                tint = tint,
                                modifier = Modifier
                                    .size(26.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )
                        },
                        label = { Text(stringResource(item.labelRes), style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        },
        ) { innerPadding ->
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            transitionSpec = {
                // "Console scan": the old page drifts left and fades quickly,
                // the new page eases in from the right with a tiny scale-up.
                if (reduceMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                } else {
                    (fadeIn(tween(tokens.enterMs + 20, easing = PhEasing.Emphasized)) +
                        slideInHorizontally(
                            tween(tokens.enterMs + 40, easing = PhEasing.Emphasized),
                        ) { it / 12 } +
                        scaleIn(
                            animationSpec = tween(tokens.enterMs + 40, easing = PhEasing.Emphasized),
                            initialScale = 0.985f,
                        ))
                        .togetherWith(
                            fadeOut(tween(160, easing = PhEasing.Exit)) +
                                slideOutHorizontally(
                                    tween(200, easing = PhEasing.Exit),
                                ) { -it / 14 }
                        )
                }
            },
            label = "home_tab_scan",
        ) { tab ->
        when (tab) {
            0 -> ExploreScreen(
                modifier = Modifier.fillMaxSize(),
                onNavigateToRepo = onNavigateToRepo,
                onNavigateToUser = onNavigateToUser,
                onNavigateToFeedSources = onNavigateToFeedSources,
                refreshTrigger = exploreRefreshTrigger,
            )
            1 -> ReposScreen(
                modifier = Modifier.fillMaxSize(),
                onNavigateToRepo = onNavigateToRepo,
                onNavigateToUser = onNavigateToUser,
                initialTab = if (reposTabIndex == 1) ReposTab.STARRED else ReposTab.MINE,
                onTabChanged = { reposTabIndex = if (it == ReposTab.STARRED) 1 else 0 },
            )
            else -> com.pockethub.ui.profile.ProfileScreen(
                modifier = Modifier.fillMaxSize(),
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
    }
}
