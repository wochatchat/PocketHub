package com.pockethub.ui.curated

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.ui.components.GuestGateScreen
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.profile.ProfileScreen
import com.pockethub.ui.repos.ReposScreen
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.theme.StyleSpec

/**
 * Ink & Stone shell. Same three destinations as the legacy shell (Explore,
 * Repositories, Profile) but with curated chrome: no top bar, a floating ink
 * capsule bottom bar, and an exploration screen that owns its own masthead.
 *
 * Motion: tab content crossfades and rises 12dp; the capsule indicator slides
 * on Motion.Capsule; Haptics.tick fires on every switch.
 */
@Composable
fun InkHomeScreen(
    onNavigateToSearch: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToFeedSources: () -> Unit,
    onNavigateToTrendshiftRepo: (Int) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    onNavigateToHistory: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToOfflineRepos: () -> Unit,
    requestedReposTab: ReposTab? = null,
    onReposTabRequestConsumed: () -> Unit = {},
) {
    val isGuest = LocalGuestMode.current
    val look = StyleSpec.InkStone.look()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var reposTabIndex by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(requestedReposTab) {
        requestedReposTab?.let { tab ->
            reposTabIndex = if (tab == ReposTab.STARRED) 1 else 0
            selectedTab = 1
            onReposTabRequestConsumed()
        }
    }

    val tabs = listOf(
        CuratedTab("Explore", Icons.Rounded.Explore, Icons.Outlined.Explore),
        CuratedTab("Repos", Icons.Rounded.ViewList, Icons.Outlined.ViewList),
        CuratedTab("You", Icons.Rounded.Person, Icons.Outlined.Person),
    )

    Box(Modifier.fillMaxSize().background(look.palette.canvas)) {
        AnimatedContent(
            targetState = selectedTab,
            label = "ink_tab_content",
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 40)) + slideInVertically(tween(260)) { it / 14 })
                    .togetherWith(fadeOut(tween(120)))
            },
        ) { tab ->
            when (tab) {
                0 -> InkExploreScreen(
                    vm = hiltViewModel(),
                    look = look,
                    onNavigateToRepo = onNavigateToRepo,
                    onNavigateToUser = onNavigateToUser,
                    onNavigateToFeedSources = onNavigateToFeedSources,
                    onNavigateToTrendshiftRepo = onNavigateToTrendshiftRepo,
                    onNavigateToSearch = { onNavigateToSearch("") },
                    modifier = Modifier.fillMaxSize(),
                )
                1 -> if (isGuest) {
                    GuestGateScreen(onLogin = {}, modifier = Modifier.fillMaxSize())
                } else {
                    ReposScreen(
                        modifier = Modifier.fillMaxSize(),
                        onNavigateToRepo = onNavigateToRepo,
                        onNavigateToUser = onNavigateToUser,
                        initialTab = if (reposTabIndex == 1) ReposTab.STARRED else ReposTab.MINE,
                        onTabChanged = { reposTabIndex = if (it == ReposTab.STARRED) 1 else 0 },
                    )
                }
                else -> if (isGuest) {
                    GuestGateScreen(onLogin = {}, modifier = Modifier.fillMaxSize())
                } else {
                    ProfileScreen(
                        modifier = Modifier.fillMaxSize(),
                        onNavigateToSettings = onNavigateToSettings,
                        onNavigateToUserDetail = onNavigateToUser,
                        onNavigateToIssue = onNavigateToIssue,
                        onNavigateToPR = onNavigateToPR,
                        onNavigateToUser = { onNavigateToUser(it) },
                        onNavigateToDownloads = onNavigateToDownloads,
                        onNavigateToHistory = onNavigateToHistory,
                        onNavigateToOfflineRepos = onNavigateToOfflineRepos,
                        onNavigateToReposTab = { tb ->
                            reposTabIndex = if (tb == ReposTab.STARRED) 1 else 0
                            selectedTab = 1
                        },
                        onNavigateToNotifications = {},
                        onBack = {},
                        showTopBar = false,
                    )
                }
            }
        }

        CuratedBottomCapsule(
            items = tabs,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            look = look,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
