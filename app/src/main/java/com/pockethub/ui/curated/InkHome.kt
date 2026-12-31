package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pockethub.ui.components.GuestGateScreen
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.explore.ExploreScreen
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.look

/**
 * Ink & Stone home shell: the three destinations sit behind the floating
 * capsule. Legacy screens are embedded unchanged so every existing callback
 * and state pipeline keeps working; only the chrome and the explore surface
 * are new. Content gets 96dp bottom inset so the capsule never covers rows.
 */
@Composable
fun InkHomeScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToFeedSources: () -> Unit,
    onNavigateToSearch: () -> Unit = {},
    onNavigateToTrendshiftRepo: (Int) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToUserTab: (String, Int) -> Unit = { _, _ -> },
    onNavigateToHistory: () -> Unit = {},
    onNavigateToDownloads: () -> Unit = {},
    requestedReposTab: ReposTab? = null,
    onReposTabRequestConsumed: () -> Unit = {},
    onNavigateToOfflineRepos: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
) {
    // The shell is shared by both curated styles: read the active one instead
    // of assuming Ink so Jewel's stroke/bottom pill stay in its own palette.
    val look = com.pockethub.ui.theme.LocalStyleSpec.current?.look ?: StyleSpec.InkStone.look
    val pal = look.palette
    val isGuest = LocalGuestMode.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var reposTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var exploreRefreshTrigger by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(requestedReposTab) {
        requestedReposTab?.let { tab ->
            reposTabIndex = if (tab == ReposTab.STARRED) 1 else 0
            selectedTab = 1
            onReposTabRequestConsumed()
        }
    }

    // Each surface owns its own capsule clearance (Explore footer 110dp, Repos
    // / Profile list contentPadding 132dp). Applying a second bottom inset in
    // the shell stacked up to ~200dp of dead scroll space below the last row.
    // Centered guest gates have no list padding of their own, so they keep a
    // bottom inset wide enough to clear the floating capsule.
    val guestInset = Modifier.padding(bottom = 92.dp)
    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        when (selectedTab) {
            0 -> ExploreScreen(
                modifier = Modifier,
                refreshTrigger = exploreRefreshTrigger,
                onNavigateToRepo = onNavigateToRepo,
                onNavigateToUser = onNavigateToUser,
                onNavigateToFeedSources = onNavigateToFeedSources,
                onNavigateToTrendshiftRepo = onNavigateToTrendshiftRepo,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings,
            )
            1 -> if (isGuest) {
                GuestGateScreen(onLogin = onNavigateToLogin, modifier = guestInset)
            } else {
                CuratedReposScreen(
                    look = look,
                    vm = androidx.hilt.navigation.compose.hiltViewModel(),
                    initialTab = if (reposTabIndex == 1) ReposTab.STARRED else ReposTab.MINE,
                    onTabChanged = { reposTabIndex = if (it == ReposTab.STARRED) 1 else 0 },
                    onNavigateToRepo = onNavigateToRepo,
                    onNavigateToUser = onNavigateToUser,
                    onNavigateToSettings = onNavigateToSettings,
                    modifier = Modifier,
                )
            }
            else -> if (isGuest) {
                GuestGateScreen(onLogin = onNavigateToLogin, modifier = guestInset)
            } else {
                CuratedProfileScreen(
                    look = look,
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToUserDetail = onNavigateToUser,
                    onNavigateToIssue = onNavigateToIssue,
                    onNavigateToPR = onNavigateToPR,
                    onNavigateToReposTab = { tab ->
                        reposTabIndex = if (tab == ReposTab.STARRED) 1 else 0
                        selectedTab = 1
                    },
                    onNavigateToDownloads = onNavigateToDownloads,
                    onNavigateToHistory = onNavigateToHistory,
                    onNavigateToNotifications = onNavigateToNotifications,
                    onNavigateToLogin = onNavigateToLogin,
                    modifier = Modifier,
                )
            }
        }
        CuratedBottomCapsule(
            items = inkTabs,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            look = look,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private val inkTabs = listOf(
    CuratedTab("Discover", Icons.Outlined.Home, Icons.Outlined.Home),
    CuratedTab("Repos", Icons.Outlined.Bookmarks, Icons.Outlined.Bookmarks),
    CuratedTab("Profile", Icons.Outlined.Person, Icons.Outlined.Person),
)
