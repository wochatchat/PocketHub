package com.pockethub.ui.curated

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.model.Repository
import com.pockethub.ui.repo.RepoDetailViewModel
import com.pockethub.ui.repo.deleteRelease
import com.pockethub.ui.repo.dispatchWorkflow
import com.pockethub.ui.repo.fork
import com.pockethub.ui.repo.deleteRepository
import com.pockethub.ui.repo.toggleVisibility
import com.pockethub.ui.repo.WorkflowDispatchDialog
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.theme.GlyphDisc
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import com.pockethub.ui.markdown.LinkKind
import com.pockethub.ui.theme.Hairline

/** Ink metric pair — identical to the explore / repos plates. */
private val DetailStarBlue = Color(0xFF2563EB)
private val DetailForkAmber = Color(0xFFD97706)

/**
 * Scroll-driven collapse state for the repo-detail masthead.
 *
 * The host screen owns one instance and feeds it scroll deltas through a
 * `NestedScrollConnection`; the header reads it to shrink the masthead and to
 * fade the repo name into the pinned top bar (collapsing-toolbar behaviour).
 */
@Stable
class CollapsingHeaderState {
    /** Natural height of the masthead block, measured once it is laid out. */
    var expandedHeightPx by mutableFloatStateOf(0f)

    /** How much of the masthead is currently scrolled away (0 = expanded). */
    var collapsedPx by mutableFloatStateOf(0f)

    /** 0 = expanded, 1 = fully collapsed. */
    val fraction: Float
        get() = if (expandedHeightPx > 0f) (collapsedPx / expandedHeightPx).coerceIn(0f, 1f) else 0f
}

/**
 * Curated repo-detail chrome: pinned top bar, collapsing masthead, pinned tab
 * strip. The tab bodies stay the legacy [Overview]/[Code]/[Issues]…
 * composables so every pipe (README rendering, translation, code browsing,
 * workflow dispatch) keeps working unchanged; only the shell around them is
 * curated.
 *
 * The masthead is the single home for repo facts (name, description, metrics,
 * owner, homepage, licence, topics) — the overview tab no longer repeats them.
 * It collapses with the scroll like a Material collapsing toolbar and the repo
 * name fades into the pinned bar.
 *
 * Ink & Stone: white masthead plate with overhanging display rank, black disc
 * glyph + star/fork metrics, black segmented tab pill.
 * Jewel Serif Night: jewel-tile header (hue from the repo id) with serif name,
 * one white tab pill with a black selected capsule.
 */
@Composable
fun CuratedRepoHeader(
    look: StyleLook,
    owner: String,
    repo: String,
    data: Repository?,
    isStarred: Boolean,
    isForking: Boolean,
    isPinned: Boolean,
    isWatching: Boolean,
    canDelete: Boolean,
    isBusy: Boolean,
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    onBack: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleWatch: () -> Unit,
    onToggleStar: () -> Unit,
    onFork: () -> Unit,
    onShare: () -> Unit,
    onToggleVisibility: () -> Unit,
    onDelete: () -> Unit,
    onTopicClick: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
    collapse: CollapsingHeaderState,
) {
    val pal = look.palette
    val density = LocalDensity.current
    Column(Modifier.fillMaxWidth().background(pal.canvas)) {
        // Pinned top bar — the repo name fades in as the masthead scrolls away.
        Column(Modifier.statusBarsPadding().padding(horizontal = look.metrics.margin)) {
            HeaderBar(
                look = look,
                owner = owner,
                repo = repo,
                isPinned = isPinned,
                isWatching = isWatching,
                canDelete = canDelete,
                isBusy = isBusy,
                collapse = collapse,
                onBack = onBack,
                onTogglePin = onTogglePin,
                onToggleWatch = onToggleWatch,
                onToggleVisibility = onToggleVisibility,
                onDelete = onDelete,
            )
            Spacer(Modifier.height(4.dp))
        }

        // Collapsing block: laid out at its natural height, then clipped and
        // translated up as the scroll progresses.
        val visibleHeight = if (collapse.expandedHeightPx > 0f) {
            (collapse.expandedHeightPx - collapse.collapsedPx).coerceAtLeast(0f)
        } else {
            null
        }
        Box(
            Modifier.fillMaxWidth()
                .then(
                    if (visibleHeight != null) Modifier.height(with(density) { visibleHeight.toDp() })
                    else Modifier,
                )
                .clipToBounds(),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .offset { IntOffset(0, -collapse.collapsedPx.roundToInt()) }
                    .onSizeChanged { collapse.expandedHeightPx = it.height.toFloat() }
                    .padding(horizontal = look.metrics.margin),
            ) {
                when (look.spec) {
                    StyleSpec.JewelSerifNight -> JewelMasthead(
                        look, owner, repo, data, onTopicClick, onNavigateToRepo, onLinkClick,
                    )
                    StyleSpec.InkStone -> InkMasthead(
                        look, owner, repo, data, onTopicClick, onNavigateToRepo, onLinkClick,
                    )
                }
                Spacer(Modifier.height(14.dp))
                ActionStrip(
                    look = look,
                    isStarred = isStarred,
                    isForking = isForking,
                    isStarDisabled = data == null,
                    onToggleStar = onToggleStar,
                    onFork = onFork,
                    onShare = onShare,
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        // Pinned tab strip.
        Column(Modifier.padding(horizontal = look.metrics.margin)) {
            if (look.spec == StyleSpec.JewelSerifNight) {
                JewelTabPill(look, tabs, selectedIndex, onSelectTab)
            } else {
                InkTabSegments(look, tabs, selectedIndex, onSelectTab)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ── Top bar ───────────────────────────────────────────────────────────────────

@Composable
private fun HeaderBar(
    look: StyleLook,
    owner: String,
    repo: String,
    isPinned: Boolean,
    isWatching: Boolean,
    canDelete: Boolean,
    isBusy: Boolean,
    collapse: CollapsingHeaderState,
    onBack: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleWatch: () -> Unit,
    onToggleVisibility: () -> Unit,
    onDelete: () -> Unit,
) {
    val pal = look.palette
    val view = androidx.compose.ui.platform.LocalView.current
    var menuOpen = remember { androidx.compose.runtime.mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        GhostIcon(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) {
            Haptics.tick(view); onBack()
        }
        Spacer(Modifier.width(4.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(owner, pal.secondary)
            Spacer(Modifier.width(6.dp))
            // Only reads the collapse state in the draw phase — no recomposition
            // of the bar while scrolling.
            Eyebrow(
                text = repo,
                color = pal.ink,
                modifier = Modifier.graphicsLayer { alpha = collapse.fraction },
            )
        }
        GhostIcon(
            look,
            Icons.Outlined.PushPin,
            stringResource(if (isPinned) R.string.cd_unpin else R.string.cd_pin),
            tint = if (isPinned) pal.accent else pal.ink,
        ) { Haptics.tick(view); onTogglePin() }
        Box {
            GhostIcon(look, Icons.Outlined.MoreHoriz, stringResource(R.string.cd_repo_actions)) {
                Haptics.tick(view); menuOpen.value = true
            }
            androidx.compose.material3.DropdownMenu(
                expanded = menuOpen.value,
                onDismissRequest = { menuOpen.value = false },
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(if (isWatching) R.string.cd_unwatch else R.string.cd_watch)) },
                    leadingIcon = {
                        Icon(if (isWatching) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff, null)
                    },
                    onClick = { menuOpen.value = false; onToggleWatch() },
                )
                if (canDelete) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.cd_toggle_visibility)) },
                        leadingIcon = { Icon(Icons.Outlined.LockOpen, null) },
                        onClick = { menuOpen.value = false; onToggleVisibility() },
                        enabled = !isBusy,
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete_repo_action), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen.value = false; onDelete() },
                        enabled = !isBusy,
                    )
                }
            }
        }
    }
}

/** Flat circular ghost button — well fill for Ink, hairline ring for Jewel. */
@Composable
private fun GhostIcon(
    look: StyleLook,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color = look.palette.ink,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = CircleShape
    val m = if (jewel) Modifier.border(1.dp, pal.rule, shape) else Modifier
    Box(
        m.size(38.dp).background(if (jewel) Color.Transparent else pal.well, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

// ── Mastheads ─────────────────────────────────────────────────────────────────

@Composable
private fun InkMasthead(
    look: StyleLook,
    owner: String,
    repo: String,
    data: Repository?,
    onTopicClick: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.plate)
    Column(
        Modifier.fillMaxWidth()
            .sharedPlateFor(CuratedSharedKeys.repoPlate("$owner/$repo"), look.shape.plate)
            .background(pal.plate, shape)
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Eyebrow(owner, pal.tertiary)
                Spacer(Modifier.height(4.dp))
                InkDisplay(
                    text = repo, color = pal.ink, size = 30, maxLines = 2,
                    modifier = Modifier.sharedElementFor(CuratedSharedKeys.repo("$owner/$repo"), 6.dp),
                )
                data?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium.copy(color = pal.secondary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (data?.private == true) {
                    Icon(Icons.Outlined.Lock, null, tint = pal.tertiary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.height(6.dp))
                }
                MonoLabel(
                    text = data?.language ?: "—",
                    color = pal.tertiary,
                    size = 11,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Bottom) {
            Metric(
                value = curatedCount((data?.stars ?: 0).toLong()),
                unit = "stars",
                color = DetailStarBlue,
                valueSize = 20,
                unitSize = 11,
            )
            Metric(
                value = curatedCount((data?.forks ?: 0).toLong()),
                unit = "forks",
                color = DetailForkAmber,
                valueSize = 20,
                unitSize = 11,
            )
            Metric(
                value = curatedCount((data?.openIssues ?: 0).toLong()),
                unit = "issues",
                color = pal.ink,
                valueSize = 20,
                unitSize = 11,
            )
        }
        if (data != null) {
            Spacer(Modifier.height(14.dp))
            Hairline(Modifier.fillMaxWidth(), pal.rule)
            Spacer(Modifier.height(14.dp))
            CuratedMastheadInfo(
                look = look,
                data = data,
                jewel = false,
                onTopicClick = onTopicClick,
                onNavigateToRepo = onNavigateToRepo,
                onLinkClick = onLinkClick,
            )
        }
    }
}

@Composable
private fun JewelMasthead(
    look: StyleLook,
    owner: String,
    repo: String,
    data: Repository?,
    onTopicClick: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
) {
    val pal = look.palette
    val hue = look.palette.jewelAt(owner.length + repo.length)
    val shape = RoundedCornerShape(look.shape.hero)
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .sharedPlateFor(CuratedSharedKeys.repoPlate("$owner/$repo"), look.shape.hero)
                .background(hue.copy(alpha = 0.16f), shape)
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Eyebrow(owner, pal.secondary)
            Spacer(Modifier.height(8.dp))
            Text(
                text = repo,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = com.pockethub.ui.theme.PlayfairFamily,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Medium,
                    color = pal.ink,
                    lineHeight = 34.sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.sharedElementFor(CuratedSharedKeys.repo("$owner/$repo"), 8.dp),
            )
            data?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium.copy(color = pal.secondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    GlyphDisc(hue, size = 18.dp) {
                        Icon(Icons.Outlined.Star, null, tint = Color.Black, modifier = Modifier.size(10.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    MonoLabel(curatedCount((data?.stars ?: 0).toLong()), pal.ink)
                    Spacer(Modifier.width(14.dp))
                    GlyphDisc(hue, size = 18.dp) {
                        Icon(Icons.Outlined.Share, null, tint = Color.Black, modifier = Modifier.size(10.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    MonoLabel(curatedCount((data?.forks ?: 0).toLong()), pal.ink)
                }
                MonoLabel(data?.language ?: "", pal.secondary)
            }
            if (data != null) {
                Spacer(Modifier.height(14.dp))
                Hairline(Modifier.fillMaxWidth(), pal.rule)
                Spacer(Modifier.height(14.dp))
                CuratedMastheadInfo(
                    look = look,
                    data = data,
                    jewel = true,
                    onTopicClick = onTopicClick,
                    onNavigateToRepo = onNavigateToRepo,
                    onLinkClick = onLinkClick,
                )
            }
        }
    }
}

// ── Tab strips ────────────────────────────────────────────────────────────────

@Composable
private fun InkTabSegments(look: StyleLook, tabs: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val pal = look.palette
    Row(
        Modifier.fillMaxWidth().background(pal.well, RoundedCornerShape(look.shape.pill)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                Modifier.weight(1f)
                    .padding(3.dp)
                    .background(if (selected) pal.inverted else Color.Transparent, RoundedCornerShape(look.shape.pill))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) },
                    )
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = LexendFamily,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) pal.onInverted else pal.secondary,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun JewelTabPill(look: StyleLook, tabs: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val pal = look.palette
    // The single white capsule on the screen; selected item is a black capsule
    // nested inside (white-on-black, mirroring the selected state of the picker).
    LazyRow(
        Modifier.fillMaxWidth().background(pal.inverted, RoundedCornerShape(look.shape.pill)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(tabs) { index, label ->
            val selected = index == selectedIndex
            Box(
                Modifier
                    .background(
                        if (selected) Color.Black else Color.Transparent,
                        RoundedCornerShape(look.shape.pill),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) },
                    )
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) Color.White else Color.Black,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

// ── Action strip ──────────────────────────────────────────────────────────────

@Composable
private fun ActionStrip(
    look: StyleLook,
    isStarred: Boolean,
    isForking: Boolean,
    isStarDisabled: Boolean,
    onToggleStar: () -> Unit,
    onFork: () -> Unit,
    onShare: () -> Unit,
) {
    val pal = look.palette
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PillAction(
            look = look,
            label = stringResource(if (isStarred) R.string.cd_unstar else R.string.cd_star),
            icon = Icons.Outlined.Star,
            filled = isStarred,
            enabled = !isStarDisabled,
            modifier = Modifier.weight(1f),
            onClick = onToggleStar,
        )
        PillAction(
            look = look,
            label = stringResource(R.string.action_fork),
            icon = Icons.Outlined.BookmarkBorder,
            filled = false,
            enabled = !isForking && !isStarDisabled,
            modifier = Modifier.weight(1f),
            onClick = onFork,
        )
        PillAction(
            look = look,
            label = stringResource(R.string.action_share),
            icon = Icons.Outlined.Share,
            filled = false,
            enabled = true,
            modifier = Modifier.weight(1f),
            onClick = onShare,
        )
    }
}

@Composable
private fun PillAction(
    look: StyleLook,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    filled: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = if (filled) pal.inverted else pal.plate
    val fg = if (filled) pal.onInverted else pal.ink
    val view = androidx.compose.ui.platform.LocalView.current
    Row(
        modifier
            .background(bg, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = { Haptics.tick(view); onClick() },
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg.copy(alpha = if (enabled) 1f else 0.4f),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


/**
 * Dialogs for the repo detail screen (fork / visibility / delete / dispatch).
 * Hosted here because both the curated branch and the legacy Scaffold render
 * this same host — state is owned by RepoDetailScreen.
 */
@Composable
internal fun CuratedRepoDialogs(
    owner: String,
    repo: String,
    vm: RepoDetailViewModel,
    repoData: com.pockethub.data.model.Repository?,
    showForkDialog: Boolean,
    onDismissFork: () -> Unit,
    showVisibilityDialog: Boolean,
    onDismissVisibility: () -> Unit,
    showDeleteDialog: Boolean,
    onDismissDelete: () -> Unit,
    showDispatchDialog: Boolean,
    onDismissDispatch: () -> Unit,
) {
    val isForking by vm.isForking.collectAsState()
    val isDeleting by vm.isDeleting.collectAsState()
    val isTogglingVisibility by vm.isTogglingVisibility.collectAsState()
    val isDispatching by vm.isDispatching.collectAsState()
    val isLoadingWorkflows by vm.isLoadingWorkflows.collectAsState()
    val isLoadingBranches by vm.isLoadingBranches.collectAsState()
    val workflows by vm.workflows.collectAsState()
    val branches by vm.branches.collectAsState()

    if (showForkDialog) {
        var forkName by remember { mutableStateOf(repo) }
        // Keep the dialog (and its spinner) up until the request settles; the
        // screen shows the outcome in a snackbar.
        var wasForking by remember { mutableStateOf(false) }
        LaunchedEffect(isForking) {
            if (wasForking && !isForking) onDismissFork()
            wasForking = isForking
        }
        AlertDialog(
            onDismissRequest = { if (!isForking) onDismissFork() },
            title = { Text(stringResource(R.string.fork_dialog_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.fork_dialog_message, "$owner/$repo"))
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = forkName,
                        onValueChange = { forkName = it },
                        singleLine = true,
                        enabled = !isForking,
                        label = { Text(stringResource(R.string.fork_dialog_name_label)) },
                        isError = forkName.trim().isEmpty(),
                        supportingText = {
                            if (forkName.trim().isEmpty()) {
                                Text(stringResource(R.string.fork_dialog_name_required))
                            }
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.fork(owner, repo, newName = forkName) },
                    enabled = !isForking && forkName.trim().isNotEmpty(),
                ) {
                    if (isForking) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp)
                    } else {
                        Text(stringResource(R.string.action_fork))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissFork, enabled = !isForking) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showVisibilityDialog) {
        val goingPrivate = repoData?.private != true
        AlertDialog(
            onDismissRequest = { if (!isTogglingVisibility) onDismissVisibility() },
            title = { Text(stringResource(R.string.visibility_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        if (goingPrivate) R.string.visibility_to_private_warning
                        else R.string.visibility_to_public_warning,
                        "$owner/$repo",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissVisibility()
                        vm.toggleVisibility(owner, repo)
                    },
                    enabled = !isTogglingVisibility,
                ) {
                    Text(
                        if (goingPrivate) stringResource(R.string.visibility_action_private)
                        else stringResource(R.string.visibility_action_public),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissVisibility, enabled = !isTogglingVisibility) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDeleteDialog) {
        val expected = "$owner/$repo"
        var deleteInput by remember { mutableStateOf(expected) }
        AlertDialog(
            onDismissRequest = { if (!isDeleting) onDismissDelete() },
            title = { Text(stringResource(R.string.delete_repo_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.delete_repo_warning, expected),
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deleteInput,
                        onValueChange = { deleteInput = it },
                        label = { Text(stringResource(R.string.delete_repo_confirm_label, expected)) },
                        singleLine = true,
                        enabled = !isDeleting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissDelete()
                        vm.deleteRepository(owner, repo)
                    },
                    enabled = deleteInput.trim() == expected && !isDeleting,
                ) { Text(stringResource(R.string.delete_repo_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = onDismissDelete, enabled = !isDeleting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDispatchDialog) {
        WorkflowDispatchDialog(
            workflows = workflows,
            branches = branches,
            isLoading = isLoadingWorkflows,
            isLoadingBranches = isLoadingBranches,
            defaultBranch = repoData?.defaultBranch,
            isDispatching = isDispatching,
            currentBranch = vm.workflowBranch.value,
            onDismiss = { if (!isDispatching) onDismissDispatch() },
            onDispatch = { workflowId, ref ->
                vm.dispatchWorkflow(owner, repo, workflowId, ref)
            },
        )
    }
}
