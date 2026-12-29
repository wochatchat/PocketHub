package com.pockethub.ui.curated

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.model.Repository
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.repos.RepoFilter
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.repos.ReposViewModel
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.Motion
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.StyleLook

/** Ink & Stone metric palette (same pair as the explore card). */
private val InkStarBlue = Color(0xFF2563EB)
private val InkForkAmber = Color(0xFFD97706)

/**
 * Curated Repos screen — Ink & Stone and Jewel Serif Night share the data
 * pipeline (ReposViewModel) but each has its own composition.
 *
 * Ink: masthead display + segmented tab picker + white plates with ghost rank.
 * Jewel: serif gallery header + one white pill + jewel-tone tiles with blobs.
 */
@Composable
fun CuratedReposScreen(
    look: StyleLook,
    vm: ReposViewModel,
    initialTab: ReposTab,
    onTabChanged: (ReposTab) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val repos by vm.repos.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val tab by vm.currentTab.collectAsStateWithLifecycle()
    val filter by vm.currentFilter.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(initialTab) {
        if (vm.currentTab.value != initialTab) {
            vm.switchTab(initialTab)
            onTabChanged(initialTab)
        } else if (vm.repos.value.isEmpty() && !vm.isLoading.value) {
            vm.refresh()
        }
    }

    when (look.spec) {
        StyleSpec.JewelSerifNight -> JewelReposList(
            look = look, repos = repos, isLoading = isLoading, error = error,
            tab = tab, filter = filter,
            onTab = { t -> if (t != tab) { vm.switchTab(t); onTabChanged(t) } },
            onFilter = { f -> if (f != filter) vm.setFilter(f) },
            onRetry = { vm.refresh() },
            onNavigateToRepo = onNavigateToRepo,
            onNavigateToUser = onNavigateToUser,
            onNavigateToSettings = onNavigateToSettings,
            modifier = modifier,
        )
        StyleSpec.InkStone -> InkReposList(
            look = look, repos = repos, isLoading = isLoading, error = error,
            tab = tab, filter = filter,
            onTab = { t -> if (t != tab) { vm.switchTab(t); onTabChanged(t) } },
            onFilter = { f -> if (f != filter) vm.setFilter(f) },
            onRetry = { vm.refresh() },
            onNavigateToRepo = onNavigateToRepo,
            onNavigateToUser = onNavigateToUser,
            onNavigateToSettings = onNavigateToSettings,
            modifier = modifier,
        )
    }
}

// ── Ink & Stone ───────────────────────────────────────────────────────────────

@Composable
private fun InkReposList(
    look: StyleLook,
    repos: List<Repository>,
    isLoading: Boolean,
    error: String?,
    tab: ReposTab,
    filter: RepoFilter,
    onTab: (ReposTab) -> Unit,
    onFilter: (RepoFilter) -> Unit,
    onRetry: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val view = LocalView.current
    LazyColumn(
        modifier = modifier.fillMaxSize().background(pal.canvas),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "repos_ink_header") {
            Column(Modifier.statusBarsPadding().padding(horizontal = 22.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("pockethub · shelf", pal.secondary, tracking = 1.2f)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(pal.well)
                            .clickable { Haptics.tick(view); onNavigateToSettings() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.curated_profile_action_settings), tint = pal.ink, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(22.dp))
                InkDisplay(
                    text = if (tab == ReposTab.STARRED) "Starred,\nkept close." else "Your repos,\nsquared away.",
                    color = pal.ink,
                    size = 34,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.padding(start = 142.dp).width(96.dp).height(3.dp)
                        .clip(RoundedCornerShape(2.dp)).background(InkStarBlue),
                )
                Spacer(Modifier.height(18.dp))
            }
        }
        item(key = "repos_ink_tabs") {
            Column(Modifier.padding(horizontal = 22.dp)) {
                InkRepoTabPicker(tab, onTab)
                Spacer(Modifier.height(6.dp))
                InkRepoFilterRow(filter, onFilter)
            }
        }
        when {
            isLoading && repos.isEmpty() -> items(5, key = { "repos_ink_sk_$it" }) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp)
                        .height(112.dp).clip(RoundedCornerShape(20.dp)).background(pal.plate),
                )
            }
            error != null && repos.isEmpty() -> item(key = "repos_ink_err") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error, color = pal.secondary, style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Try again",
                        color = InkStarBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { Haptics.tick(view); onRetry() },
                    )
                }
            }
            repos.isEmpty() -> item(key = "repos_ink_empty") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.curated_repo_empty),
                        color = pal.secondary,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp),
                    )
                }
            }
            else -> itemsIndexed(repos, key = { _, it -> "repo_${it.id}" }) { index, repo ->
                InkRepoRow(repo, index + 1, look) {
                    Haptics.tick(view)
                    onNavigateToRepo(repo.owner.login, repo.name)
                }
            }
        }
        item(key = "repos_ink_footer") {
            Column(
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "— that's the whole shelf —",
                    style = TextStyle(fontFamily = LexendFamily, fontStyle = FontStyle.Italic, fontSize = 13.sp, color = pal.tertiary),
                )
            }
        }
    }
}

@Composable
private fun InkRepoTabPicker(tab: ReposTab, onTab: (ReposTab) -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp))
            .background(Color(0xFFE3E4E6)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(ReposTab.MINE to "Mine", ReposTab.STARRED to "Starred").forEach { (value, label) ->
            val selected = value == tab
            Box(
                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (selected) Color(0xFF0A0A0B) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (!selected) { Haptics.tick(view); onTab(value) } },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = TextStyle(
                        fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp, color = if (selected) Color.White else Color(0xFF5F6368),
                    ),
                )
            }
        }
    }
}

@Composable
private fun InkRepoFilterRow(filter: RepoFilter, onFilter: (RepoFilter) -> Unit) {
    val labels = mapOf(
        RepoFilter.ALL to "All",
        RepoFilter.OWNER to "Owner",
        RepoFilter.MEMBER to "Member",
        RepoFilter.PUBLIC to "Public",
        RepoFilter.PRIVATE to "Private",
        RepoFilter.FORKS to "Forks",
    )
    LazyRow(
        contentPadding = PaddingValues(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(RepoFilter.entries) { f ->
            val selected = f == filter
            Box(
                Modifier.clip(RoundedCornerShape(18.dp))
                    .background(if (selected) Color(0xFF111111) else Color(0xFFE3E4E6))
                    .clickable { onFilter(f) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    labels[f] ?: f.name,
                    style = TextStyle(
                        fontFamily = LexendFamily, fontWeight = FontWeight.Medium,
                        fontSize = 12.sp, color = if (selected) Color(0xFFF1F2F4) else Color(0xFF111111),
                    ),
                )
            }
        }
    }
}

@Composable
private fun InkRepoRow(repo: Repository, rank: Int, look: StyleLook, onClick: () -> Unit) {
    val pal = look.palette
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.982f else 1f,
        animationSpec = Motion.PressIn,
        label = "ink_repo_press",
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        Box(
            Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(4.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x14101014), spotColor = Color(0x24101014))
                .clip(RoundedCornerShape(20.dp)).background(pal.plate)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
        ) {
            Text(
                text = rank.toString().padStart(2, '0'),
                modifier = Modifier.align(Alignment.TopStart).graphicsLayer {
                    translationX = -4.dp.toPx(); translationY = -6.dp.toPx()
                },
                style = TextStyle(
                    fontFamily = LexendFamily, fontWeight = FontWeight.ExtraBold,
                    fontSize = 44.sp, letterSpacing = (-1).sp, color = Color(0x0F0A0A0B),
                ),
            )
            Column(Modifier.padding(start = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp)) {
                        if (!repo.owner.avatarUrl.isNullOrBlank()) {
                            com.pockethub.ui.components.PhAsyncImage(
                                model = repo.owner.avatarUrl,
                                contentDescription = repo.owner.login,
                                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        } else {
                            Box(
                                Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFF5D547)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    (repo.owner.login.firstOrNull() ?: '·').uppercase(),
                                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0A0A0B)),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            repo.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = LexendFamily, fontWeight = FontWeight.Bold,
                                fontSize = 17.sp, letterSpacing = (-0.2).sp, color = pal.ink,
                            ),
                        )
                        Text(
                            repo.owner.login,
                            maxLines = 1,
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary),
                        )
                    }
                    if (repo.private) {
                        Text(
                            "private",
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
                        )
                    }
                }
                if (!repo.description.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        repo.description,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (repo.language != null) {
                        Box(
                            Modifier.size(7.dp).clip(CircleShape).background(
                                com.pockethub.ui.components.parseColorHex(repo.languageColor)
                                    ?: com.pockethub.ui.components.languageColorHex(repo.language)
                                        ?.let { com.pockethub.ui.components.parseColorHex(it) }
                                    ?: pal.tertiary,
                            ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(repo.language, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary))
                        Spacer(Modifier.width(12.dp))
                    }
                    repo.topics.take(2).forEach { topic ->
                        Text(
                            "#$topic",
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.tertiary),
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Star, contentDescription = null, tint = InkStarBlue, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            curatedCount(repo.stars.toLong()),
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = InkStarBlue, fontFeatureSettings = "tnum"),
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Outlined.CallSplit, contentDescription = null, tint = InkForkAmber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            curatedCount(repo.forks.toLong()),
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = InkForkAmber, fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(pal.rule))
        Spacer(Modifier.height(12.dp))
    }
}

// ── Jewel Serif Night ────────────────────────────────────────────────────────

private val CuratedJewelTeal = Color(0xFF0F4A47)
private val CuratedJewelViolet = Color(0xFF6B4FA3)
private val CuratedJewelPlum = Color(0xFF7A3858)
private val CuratedJewelNavy = Color(0xFF0B294A)
private val CuratedJewelTones = listOf(CuratedJewelTeal, CuratedJewelViolet, CuratedJewelPlum, CuratedJewelNavy)

/** Same tones as JewelExploreScreen, duplicated here to avoid widening its API. */
@Composable
private fun JewelReposList(
    look: StyleLook,
    repos: List<Repository>,
    isLoading: Boolean,
    error: String?,
    tab: ReposTab,
    filter: RepoFilter,
    onTab: (ReposTab) -> Unit,
    onFilter: (RepoFilter) -> Unit,
    onRetry: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val view = LocalView.current
    LazyColumn(
        modifier = modifier.fillMaxSize().background(pal.canvas),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 132.dp),
    ) {
        item(key = "repos_jewel_header") {
            Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("pockethub · vault", pal.ink, tracking = 1.4f)
                    Spacer(Modifier.weight(1f))
                    Eyebrow(if (tab == ReposTab.STARRED) "starred" else "yours", pal.tertiary, tracking = 1.4f)
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { Haptics.tick(view); onNavigateToSettings() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.curated_profile_action_settings), tint = pal.ink, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(22.dp))
                when (tab) {
                    ReposTab.STARRED -> JewelHeadline("Kept in ", "gold", pal.accent, pal.ink, tail = ", close at hand", size = 34)
                    else -> JewelHeadline("Your own ", "vault", pal.accent, pal.ink, tail = ", in neat rows", size = 34)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
        item(key = "repos_jewel_switcher") {
            JewelReposPill(tab, onTab)
        }
        item(key = "repos_jewel_filters") {
            JewelRepoFilterTabs(filter, onFilter)
        }
        when {
            isLoading && repos.isEmpty() -> items(3, key = { "repos_jewel_sk_$it" }) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 14.dp).height(168.dp)
                        .clip(RoundedCornerShape(30.dp)).background(Color(0xFF1F1F1F)),
                )
            }
            error != null && repos.isEmpty() -> item(key = "repos_jewel_err") {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    Text(
                        "The vault door stuck for a moment.",
                        color = pal.ink,
                        style = TextStyle(fontFamily = PlayfairFamily, fontSize = 22.sp, lineHeight = 29.sp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = pal.secondary, style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Try again",
                        color = pal.accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { Haptics.tick(view); onRetry() },
                    )
                }
            }
            repos.isEmpty() -> item(key = "repos_jewel_empty") {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    Text(
                        "An empty vault — for now.",
                        color = pal.secondary,
                        style = TextStyle(fontFamily = PlayfairFamily, fontSize = 22.sp, lineHeight = 29.sp),
                    )
                }
            }
            else -> itemsIndexed(repos, key = { _, it -> "jrepo_${it.id}" }) { index, repo ->
                JewelRepoCard(
                    repo = repo,
                    index = index,
                    look = look,
                    onClick = { Haptics.tick(view); onNavigateToRepo(repo.owner.login, repo.name) },
                    onOwnerClick = { Haptics.tick(view); onNavigateToUser(repo.owner.login) },
                )
            }
        }
        item(key = "repos_jewel_footer") {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
                Text(
                    "— end of the vault —",
                    style = TextStyle(fontFamily = PlayfairFamily, fontSize = 14.sp, color = pal.tertiary),
                )
            }
        }
    }
}

@Composable
private fun JewelReposPill(tab: ReposTab, onTab: (ReposTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(ReposTab.MINE to "Mine", ReposTab.STARRED to "Starred").forEach { (value, label) ->
            val selected = value == tab
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Color(0xFF000000) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (!selected) onTab(value) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = TextStyle(
                        fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp, color = if (selected) Color.White else Color(0xFF5F6368),
                    ),
                )
            }
        }
    }
}

@Composable
private fun JewelRepoFilterTabs(filter: RepoFilter, onFilter: (RepoFilter) -> Unit) {
    val labels = mapOf(
        RepoFilter.ALL to "All",
        RepoFilter.OWNER to "Owner",
        RepoFilter.MEMBER to "Member",
        RepoFilter.PUBLIC to "Public",
        RepoFilter.PRIVATE to "Private",
        RepoFilter.FORKS to "Forks",
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(22.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
        items(RepoFilter.entries) { f ->
            val selected = f == filter
            Eyebrow(
                text = labels[f] ?: f.name,
                color = if (selected) Color.White else Color(0xFF77746E),
                tracking = 1.4f,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onFilter(f) }
                    .padding(horizontal = 2.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun JewelRepoCard(
    repo: Repository,
    index: Int,
    look: StyleLook,
    onClick: () -> Unit,
    onOwnerClick: () -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val tone = CuratedJewelTones[index % CuratedJewelTones.size]
    val blob = look.blobs[index % look.blobs.size]
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = Motion.Lift,
        label = "jewel_repo_press",
    )
    Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Box(
            Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(30.dp)).background(tone)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(20.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        repo.owner.login,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.78f)),
                        modifier = Modifier.clickable(onClick = onOwnerClick),
                    )
                    Spacer(Modifier.weight(1f))
                    if (repo.private) {
                        Text("private", style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    repo.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold,
                        fontSize = 25.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp, color = Color.White,
                    ),
                    modifier = Modifier.padding(end = 44.dp),
                )
                if (!repo.description.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        repo.description,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = PlayfairFamily, fontSize = 15.sp, lineHeight = 21.sp, color = Color.White.copy(alpha = 0.86f)),
                        modifier = Modifier.padding(end = 44.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val lang = repo.language
                    if (lang != null) {
                        Box(
                            Modifier.size(8.dp).clip(CircleShape).background(
                                com.pockethub.ui.components.parseColorHex(repo.languageColor)
                                    ?: com.pockethub.ui.components.languageColorHex(lang)
                                        ?.let { com.pockethub.ui.components.parseColorHex(it) }
                                    ?: Color.White.copy(alpha = 0.6f),
                            ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(lang, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.86f)))
                        Spacer(Modifier.width(14.dp))
                    }
                    Icon(Icons.Outlined.Star, contentDescription = null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        curatedCount(repo.stars.toLong()),
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.86f), fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.width(14.dp))
                    Icon(Icons.Outlined.CallSplit, contentDescription = null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        curatedCount(repo.forks.toLong()),
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.86f), fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(18.dp).clickable { Haptics.tick(view) },
                    )
                }
            }
        }
        com.pockethub.ui.theme.CornerBlob(
            style = blob,
            size = 44.dp,
            modifier = Modifier.align(Alignment.TopEnd)
                .graphicsLayer { translationX = 12.dp.toPx(); translationY = (-14).dp.toPx() },
        )
    }
}

internal fun curatedCount(value: Long): String = when {
    value >= 1_000_000 -> "%.1fM".format(value / 1_000_000.0)
    value >= 10_000 -> "%.0fk".format(value / 1_000.0)
    value >= 1_000 -> "%.1fk".format(value / 1_000.0)
    else -> value.toString()
}
