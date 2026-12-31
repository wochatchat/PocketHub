package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.model.User as GhUser
import com.pockethub.ui.components.GuestGateScreen
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.profile.ProfileViewModel
import com.pockethub.ui.repos.ReposTab
import com.pockethub.ui.search.issueOwnerRepo
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.blobAt

/**
 * Curated Profile tab for both styles. Data comes from the existing
 * ProfileViewModel: the user header, starred total, and the work list
 * (assigned / mentioned / created / involved) that replaced the old
 * good-first-issues shelf.
 */
@Composable
fun CuratedProfileScreen(
    look: StyleLook,
    onNavigateToSettings: () -> Unit,
    onNavigateToUserDetail: (String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToReposTab: (ReposTab) -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToLogin: () -> Unit,
    modifier: Modifier = Modifier,
    vm: ProfileViewModel = hiltViewModel(),
) {
    val isGuest = LocalGuestMode.current
    if (isGuest) {
        Box(modifier.fillMaxSize().background(look.palette.canvas)) {
            GuestGateScreen(onLogin = onNavigateToLogin, modifier = Modifier.fillMaxSize())
        }
        return
    }
    val user by vm.user.collectAsStateWithLifecycle()
    val starredTotal by vm.starredTotal.collectAsStateWithLifecycle()
    val activeAccount by vm.activeAccount.collectAsStateWithLifecycle()
    val workTab by vm.workTab.collectAsStateWithLifecycle()
    val workItems by vm.workItems.collectAsStateWithLifecycle()
    val workLoading by vm.isLoadingWork.collectAsStateWithLifecycle()
    val workError by vm.workError.collectAsStateWithLifecycle()

    // The VM loads once in init(); re-load whenever the signed-in account
    // switches so the page can never show another account's identity/stats.
    val accountLogin = activeAccount?.login
    LaunchedEffect(accountLogin) {
        if (accountLogin != null && user?.login?.equals(accountLogin, ignoreCase = true) != true) {
            vm.loadProfile(force = true)
        }
    }
    // The work list is keyed to the signed-in login; reload on account switch.
    LaunchedEffect(accountLogin) { if (accountLogin != null) vm.refreshWorkList() }

    val actions = listOf(
        ProfileAction(stringResource(R.string.curated_profile_action_issues), Icons.Outlined.TaskAlt) {
            // Prefer the loaded profile login; fall back to the active account
            // while the profile request is still in flight. Never divert the
            // tap to Settings — that read as the Issues shortcut opening the
            // wrong screen.
            (user?.login ?: accountLogin)?.takeIf { it.isNotBlank() }?.let(onNavigateToUserDetail)
        },
        ProfileAction(stringResource(R.string.curated_profile_action_starred), Icons.Outlined.Star) { onNavigateToReposTab(ReposTab.STARRED) },
        ProfileAction(stringResource(R.string.curated_profile_action_downloads), Icons.Outlined.Download, onNavigateToDownloads),
        ProfileAction(stringResource(R.string.curated_profile_action_history), Icons.Outlined.History, onNavigateToHistory),
        ProfileAction(stringResource(R.string.curated_profile_action_notifications), Icons.Outlined.Notifications, onNavigateToNotifications),
        ProfileAction(stringResource(R.string.curated_profile_action_settings), Icons.Outlined.Settings, onNavigateToSettings),
    )

    when (look.spec) {
        StyleSpec.JewelSerifNight -> JewelProfile(
            look = look, user = user, starredTotal = starredTotal, actions = actions,
            workTab = workTab, workItems = workItems, workLoading = workLoading, workError = workError,
            onWorkTab = vm::switchWorkTab, onRetryWork = vm::refreshWorkList,
            onOpenIssue = onNavigateToIssue, onOpenPR = onNavigateToPR,
            modifier = modifier,
        )
        StyleSpec.InkStone -> InkProfile(
            look = look, user = user, starredTotal = starredTotal, actions = actions,
            workTab = workTab, workItems = workItems, workLoading = workLoading, workError = workError,
            onWorkTab = vm::switchWorkTab, onRetryWork = vm::refreshWorkList,
            onOpenIssue = onNavigateToIssue, onOpenPR = onNavigateToPR,
            modifier = modifier,
        )
    }
}

private data class ProfileAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

// ── Ink & Stone ───────────────────────────────────────────────────────────────

@Composable
private fun InkProfile(
    look: StyleLook,
    user: GhUser?,
    starredTotal: Int,
    actions: List<ProfileAction>,
    workTab: ProfileViewModel.WorkTab,
    workItems: List<com.pockethub.data.model.Issue>,
    workLoading: Boolean,
    workError: String?,
    onWorkTab: (ProfileViewModel.WorkTab) -> Unit,
    onRetryWork: () -> Unit,
    onOpenIssue: (String, String, Int) -> Unit,
    onOpenPR: (String, String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val view = LocalView.current
    LazyColumn(modifier = modifier.fillMaxSize().background(pal.canvas)) {
        item(key = "profile_ink_header") {
            Column(Modifier.statusBarsPadding().padding(horizontal = 22.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("pockethub · notebook", pal.secondary, tracking = 1.2f)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(pal.well)
                            .clickable { Haptics.tick(view); onAction(actions, actions.lastIndex, view) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = pal.ink, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(user, 64.dp, RoundedCornerShape(18.dp), pal.well, pal.ink)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            user?.name?.takeIf { it.isNotBlank() } ?: user?.login ?: "—",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = LexendFamily, fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp, letterSpacing = (-0.6).sp, color = pal.ink,
                            ),
                        )
                        Text(
                            user?.login?.let { "@$it" } ?: "",
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
                        )
                    }
                }
                if (!user?.bio.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        user?.bio ?: "",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(pal.plate)
                        .padding(horizontal = 8.dp, vertical = 14.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        InkStat(curatedCount((user?.followers ?: 0).toLong()), stringResource(R.string.curated_profile_stat_followers), pal, Modifier.weight(1f))
                        InkStat(curatedCount((user?.following ?: 0).toLong()), stringResource(R.string.curated_profile_stat_following), pal, Modifier.weight(1f))
                        InkStat(curatedCount(starredTotal.toLong()), stringResource(R.string.curated_profile_stat_starred), pal, Modifier.weight(1f))
                        InkStat(curatedCount((user?.publicRepos ?: 0).toLong()), stringResource(R.string.curated_profile_stat_repos), pal, Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        item(key = "profile_ink_actions_label") {
            Column(Modifier.padding(horizontal = 22.dp)) {
                Eyebrow("shortcuts", pal.tertiary, tracking = 1.2f)
                Spacer(Modifier.height(8.dp))
                InkActionFlow(actions, look)
                Spacer(Modifier.height(22.dp))
            }
        }
        item(key = "profile_ink_tasks_header") {
            Column(Modifier.padding(horizontal = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.curated_profile_work),
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = pal.ink),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.curated_profile_work_hint),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
                    )
                }
                Spacer(Modifier.height(10.dp))
                InkWorkTabs(workTab, onWorkTab, look)
                Spacer(Modifier.height(12.dp))
            }
        }
        when {
            workLoading && workItems.isEmpty() -> items(4, key = { "profile_ink_task_sk_$it" }) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp)
                        .height(64.dp).clip(RoundedCornerShape(16.dp)).background(pal.plate),
                )
            }
            workError != null && workItems.isEmpty() -> item(key = "profile_ink_tasks_err") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp)) {
                    Text(
                        stringResource(R.string.curated_profile_work_failed),
                        color = pal.secondary,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp),
                    )
                    Text(
                        stringResource(R.string.curated_profile_work_retry),
                        color = pal.ink,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onRetryWork() }.padding(top = 8.dp),
                    )
                }
            }
            workItems.isEmpty() -> item(key = "profile_ink_tasks_empty") {
                Text(
                    stringResource(R.string.curated_profile_work_empty),
                    color = pal.secondary,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp),
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
            else -> items(workItems, key = { "profile_ink_task_${it.id}" }) { issue ->
                InkTaskRow(issue, look) { Haptics.tick(view); openWorkItem(issue, onOpenIssue, onOpenPR) }
            }
        }
        item(key = "profile_ink_footer") {
            Column(
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "— that's the whole desk —",
                    style = TextStyle(fontFamily = LexendFamily, fontStyle = FontStyle.Italic, fontSize = 13.sp, color = pal.tertiary),
                )
            }
        }
    }
}

private fun onAction(actions: List<ProfileAction>, index: Int, view: android.view.View) {
    Haptics.tick(view)
    actions.getOrNull(index)?.onClick?.invoke()
}

/** Work-list scopes as a compact single-line row of pills. */
@Composable
private fun InkWorkTabs(workTab: ProfileViewModel.WorkTab, onWorkTab: (ProfileViewModel.WorkTab) -> Unit, look: StyleLook) {
    val pal = look.palette
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileViewModel.WorkTab.entries.forEach { tab ->
            val selected = tab == workTab
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (selected) pal.ink else pal.plate)
                    .clickable { Haptics.tick(view); onWorkTab(tab) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    workTabLabel(tab),
                    maxLines = 1,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 10.5.sp,
                        color = if (selected) pal.canvas else pal.secondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun InkStat(value: String, label: String, pal: com.pockethub.ui.theme.StylePalette, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = pal.ink, fontFeatureSettings = "tnum"),
        )
        Text(
            label,
            maxLines = 1,
            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary),
        )
    }
}

@Composable
private fun InkActionFlow(actions: List<ProfileAction>, look: StyleLook) {
    val pal = look.palette
    // Simple two-row flow: first four in a row, rest in a wrapping row.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(actions.take(4), actions.drop(4)).forEach { rowItems ->
            if (rowItems.isEmpty()) return@forEach
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { action ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(pal.plate)
                            .clickable { action.onClick() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(action.icon, contentDescription = null, tint = pal.ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            action.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = pal.ink),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared element for the issue number pill: the list row's `#42` flies into
 * the issue detail headline. Returns a plain Modifier when the row has no
 * owner/repo (e.g. search results without repo context) so the element simply
 * does not participate.
 */
@Composable
private fun issueNumberSharedModifier(issue: com.pockethub.data.model.Issue): Modifier {
    val ownerRepo = issueOwnerRepo(issue) ?: return Modifier
    return Modifier.sharedElementFor(
        CuratedSharedKeys.issue(ownerRepo.first, ownerRepo.second, issue.number), 4.dp,
    )
}

@Composable
private fun InkTaskRow(issue: com.pockethub.data.model.Issue, look: StyleLook, onClick: () -> Unit) {
    val pal = look.palette
    val isPr = issue.pullRequest != null
    val repoFullName = issueOwnerRepo(issue)?.let { (o, n) -> "$o/$n" }
    val stamp = issue.updatedAt ?: issue.createdAt
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.plate)
                .clickable(onClick = onClick).padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(7.dp).clip(CircleShape).background(if (isPr) pal.ink else pal.tertiary),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isPr) "PR" else "ISSUE",
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (isPr) pal.ink else pal.tertiary),
                )
                Spacer(Modifier.width(8.dp))
                if (repoFullName != null) {
                    Text(
                        repoFullName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = pal.secondary),
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (!stamp.isNullOrBlank()) {
                    Text(
                        curatedAgo(stamp),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                issue.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp, color = pal.ink),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = issue.labels.firstOrNull()
                if (label != null) {
                    val labelColor = com.pockethub.ui.components.parseColorHex(label.color)
                    Box(Modifier.size(7.dp).clip(CircleShape).background(labelColor ?: pal.tertiary))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        label.name,
                        maxLines = 1,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    "#${issue.number}",
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
                    modifier = issueNumberSharedModifier(issue),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ── Jewel Serif Night ────────────────────────────────────────────────────────

private val JewelProfileTeal = Color(0xFF0F4A47)
private val JewelProfileViolet = Color(0xFF6B4FA3)
private val JewelProfilePlum = Color(0xFF7A3858)
private val JewelProfileNavy = Color(0xFF0B294A)
private val JewelProfileTones = listOf(JewelProfileTeal, JewelProfileViolet, JewelProfilePlum, JewelProfileNavy)

@Composable
private fun JewelProfile(
    look: StyleLook,
    user: GhUser?,
    starredTotal: Int,
    actions: List<ProfileAction>,
    workTab: ProfileViewModel.WorkTab,
    workItems: List<com.pockethub.data.model.Issue>,
    workLoading: Boolean,
    workError: String?,
    onWorkTab: (ProfileViewModel.WorkTab) -> Unit,
    onRetryWork: () -> Unit,
    onOpenIssue: (String, String, Int) -> Unit,
    onOpenPR: (String, String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val view = LocalView.current
    LazyColumn(
        modifier = modifier.fillMaxSize().background(pal.canvas),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 132.dp),
    ) {
        item(key = "profile_jewel_header") {
            Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("pockethub · portrait", pal.ink, tracking = 1.4f)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { Haptics.tick(view); onAction(actions, actions.lastIndex, view) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = pal.ink, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(22.dp))
                JewelHeadline("Yours, ", "in full", pal.accent, pal.ink, tail = ", at the wall", size = 34)
                Spacer(Modifier.height(20.dp))
            }
        }
        item(key = "profile_jewel_card") {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(JewelProfileTeal).padding(20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(user, 56.dp, CircleShape, Color.White.copy(alpha = 0.15f), Color.White)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                user?.name?.takeIf { it.isNotBlank() } ?: user?.login ?: "—",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, color = Color.White),
                            )
                            Text(
                                user?.login?.let { "@$it" } ?: "",
                                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f)),
                            )
                        }
                    }
                    if (!user?.bio.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            user?.bio ?: "",
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = PlayfairFamily, fontSize = 15.sp, lineHeight = 21.sp, color = Color.White.copy(alpha = 0.86f)),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        JewelStat(curatedCount((user?.followers ?: 0).toLong()), stringResource(R.string.curated_profile_stat_followers), Modifier.weight(1f))
                        JewelStat(curatedCount((user?.following ?: 0).toLong()), stringResource(R.string.curated_profile_stat_following), Modifier.weight(1f))
                        JewelStat(curatedCount(starredTotal.toLong()), stringResource(R.string.curated_profile_stat_starred), Modifier.weight(1f))
                    }
                }
                CornerBlob(
                    style = look.blobs.first(),
                    size = 44.dp,
                    modifier = Modifier.align(Alignment.TopEnd).graphicsLayer { translationX = 12.dp.toPx(); translationY = (-14).dp.toPx() },
                )
            }
        }
        item(key = "profile_jewel_actions") {
            JewelActionFlow(actions)
        }
        item(key = "profile_jewel_tasks_label") {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(stringResource(R.string.curated_profile_work), pal.ink, tracking = 1.4f)
                Spacer(Modifier.weight(1f))
                Eyebrow(stringResource(R.string.curated_profile_work_hint), pal.tertiary, tracking = 1.2f)
            }
        }
        item(key = "profile_jewel_work_tabs") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileViewModel.WorkTab.entries.forEach { tab ->
                    val selected = tab == workTab
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (selected) Color.White else Color(0xFF1F1F1F))
                            .clickable { Haptics.tick(view); onWorkTab(tab) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            workTabLabel(tab),
                            maxLines = 1,
                            style = TextStyle(
                                fontFamily = LexendFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.75f),
                            ),
                        )
                    }
                }
            }
        }
        when {
            workLoading && workItems.isEmpty() -> items(3, key = { "profile_jewel_task_sk_$it" }) {
                Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF1F1F1F)))
            }
            workError != null && workItems.isEmpty() -> item(key = "profile_jewel_tasks_err") {
                Column {
                    Text(
                        stringResource(R.string.curated_profile_work_failed),
                        color = pal.ink,
                        style = TextStyle(fontFamily = PlayfairFamily, fontSize = 20.sp, lineHeight = 26.sp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.curated_profile_work_retry),
                        color = pal.accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onRetryWork() },
                    )
                }
            }
            workItems.isEmpty() -> item(key = "profile_jewel_tasks_empty") {
                Text(
                    stringResource(R.string.curated_profile_work_empty),
                    color = pal.secondary,
                    style = TextStyle(fontFamily = PlayfairFamily, fontSize = 18.sp),
                )
            }
            else -> itemsIndexed(workItems, key = { _, i -> "profile_jewel_task_${i.id}" }) { index, issue ->
                JewelTaskCard(issue, index, look) { Haptics.tick(view); openWorkItem(issue, onOpenIssue, onOpenPR) }
            }
        }
        item(key = "profile_jewel_footer") {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
                Text(
                    "— end of the portrait —",
                    style = TextStyle(fontFamily = PlayfairFamily, fontSize = 14.sp, color = pal.tertiary),
                )
            }
        }
    }
}

@Composable
private fun JewelStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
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

@Composable
private fun JewelActionFlow(actions: List<ProfileAction>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(actions.take(4), actions.drop(4)).forEach { rowItems ->
            if (rowItems.isEmpty()) return@forEach
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { action ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1F1F1F)).border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                            .clickable { action.onClick() }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(action.icon, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            action.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JewelTaskCard(issue: com.pockethub.data.model.Issue, index: Int, look: StyleLook, onClick: () -> Unit) {
    val tone = JewelProfileTones[index % JewelProfileTones.size]
    val blob = look.blobAt(index)
    val isPr = issue.pullRequest != null
    val repoFullName = issueOwnerRepo(issue)?.let { (o, n) -> "$o/$n" }
    val stamp = issue.updatedAt ?: issue.createdAt
    Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(tone)
                .clickable(onClick = onClick).padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isPr) "PR" else "ISSUE",
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.86f)),
                )
                Spacer(Modifier.width(8.dp))
                if (repoFullName != null) {
                    Text(
                        repoFullName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.78f)),
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (!stamp.isNullOrBlank()) {
                    Text(
                        curatedAgo(stamp),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                issue.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp, color = Color.White),
                modifier = Modifier.padding(end = 36.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = issue.labels.firstOrNull()
                if (label != null) {
                    val labelColor = com.pockethub.ui.components.parseColorHex(label.color) ?: Color.White.copy(alpha = 0.6f)
                    Box(Modifier.size(8.dp).clip(CircleShape).background(labelColor))
                    Spacer(Modifier.width(6.dp))
                    Text(label.name, style = TextStyle(fontFamily = LexendFamily, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.86f)))
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    "#${issue.number}",
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.7f)),
                    modifier = issueNumberSharedModifier(issue),
                )
            }
        }
        CornerBlob(
            style = blob,
            size = 36.dp,
            modifier = Modifier.align(Alignment.TopEnd).graphicsLayer { translationX = 10.dp.toPx(); translationY = (-12).dp.toPx() },
        )
    }
}

/** Human label for a work-list scope, mirroring the legacy workbench chips. */
@Composable
private fun workTabLabel(tab: ProfileViewModel.WorkTab): String = when (tab) {
    ProfileViewModel.WorkTab.ASSIGNED -> stringResource(R.string.work_tab_assigned)
    ProfileViewModel.WorkTab.MENTIONED -> stringResource(R.string.work_tab_mentioned)
    ProfileViewModel.WorkTab.CREATED -> stringResource(R.string.work_tab_created)
    ProfileViewModel.WorkTab.INVOLVED -> stringResource(R.string.work_tab_involved)
}

/** Open a work-list row on the right detail screen: PRs go to the PR route. */
private fun openWorkItem(
    issue: com.pockethub.data.model.Issue,
    onOpenIssue: (String, String, Int) -> Unit,
    onOpenPR: (String, String, Int) -> Unit,
) {
    val (owner, repo) = issueOwnerRepo(issue) ?: return
    if (issue.pullRequest != null) onOpenPR(owner, repo, issue.number)
    else onOpenIssue(owner, repo, issue.number)
}

// ── shared helpers ───────────────────────────────────────────────────────────

@Composable
private fun Avatar(user: GhUser?, size: androidx.compose.ui.unit.Dp, shape: androidx.compose.ui.graphics.Shape, bg: Color, ink: Color) {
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
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = ink),
            )
        }
    }
}
