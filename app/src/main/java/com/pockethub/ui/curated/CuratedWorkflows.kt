package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.repo.conclusionBadge
import com.pockethub.ui.repo.eventLabel
import com.pockethub.ui.repo.formatDateTime
import com.pockethub.ui.repo.formatDuration
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.semanticColors
import com.pockethub.ui.theme.StyleSpec

/**
 * Curated workflows tab (redesign v2): run list plus the workflow/branch
 * filter chips, restyled. Ink & Stone renders rows on a white plate separated
 * by hairlines; Jewel Serif Night renders each run as a jewel-tinted tile.
 */
@Composable
fun CuratedWorkflowsTab(
    look: StyleLook,
    runs: List<GitHubApi.WorkflowRun>,
    isLoading: Boolean = false,
    workflows: List<GitHubApi.Workflow> = emptyList(),
    branches: List<GitHubApi.Branch> = emptyList(),
    selectedWorkflowId: Long? = null,
    selectedBranch: String? = null,
    onFilterChange: (workflowId: Long?, branch: String?) -> Unit = { _, _ -> },
    onNavigateToUser: (String) -> Unit = {},
    onNavigateToWorkflowRun: (Long) -> Unit = {},
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    // Sticky filter UI: mirrors the legacy WorkflowsTab so chips don't vanish on refetch.
    var hadChips by remember { mutableStateOf(false) }
    if (workflows.isNotEmpty()) hadChips = true
    val showChips = workflows.isNotEmpty() || hadChips
    var hadBranchRow by remember { mutableStateOf(false) }
    if (branches.size > 1) hadBranchRow = true

    Column(Modifier.fillMaxSize()) {
        if (showChips) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(pal.canvas)
                    .padding(top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                CuratedFilterChipRow(
                    look = look,
                    allSelected = selectedWorkflowId == null,
                    allOnClick = { onFilterChange(null, selectedBranch) },
                    chips = workflows.map { wf ->
                        CuratedChipData(
                            key = "wf-${wf.id}",
                            label = wf.name.ifBlank { wf.path.substringAfterLast('/') },
                            selected = selectedWorkflowId == wf.id,
                            onClick = { onFilterChange(wf.id, selectedBranch) },
                        )
                    },
                )
                if (branches.size > 1 || hadBranchRow) {
                    Hairline(Modifier.padding(horizontal = look.metrics.margin), pal.rule)
                    CuratedFilterChipRow(
                        look = look,
                        allSelected = selectedBranch == null,
                        allOnClick = { onFilterChange(selectedWorkflowId, null) },
                        chips = branches.map { b ->
                            CuratedChipData(
                                key = "br-${b.name}",
                                label = b.name,
                                selected = selectedBranch == b.name,
                                onClick = { onFilterChange(selectedWorkflowId, b.name) },
                            )
                        },
                    )
                }
            }
        }
        when {
            isLoading && runs.isEmpty() -> CuratedRunsSkeleton(look)
            runs.isEmpty() -> CuratedListMessage(
                look = look,
                text = stringResource(R.string.no_workflow_runs),
                icon = Icons.Outlined.PlayArrow,
            )
            else -> CuratedRunList(
                look = look,
                jewel = jewel,
                runs = runs,
                onNavigateToUser = onNavigateToUser,
                onNavigateToWorkflowRun = onNavigateToWorkflowRun,
            )
        }
    }
}

private data class CuratedChipData(
    val key: String,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun CuratedFilterChipRow(
    look: StyleLook,
    allSelected: Boolean,
    allOnClick: () -> Unit,
    chips: List<CuratedChipData>,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = look.metrics.margin),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CuratedChip(look, jewel, stringResource(R.string.repo_filter_all), allSelected, allOnClick)
        chips.forEach { chip ->
            CuratedChip(look, jewel, chip.label, chip.selected, chip.onClick)
        }
    }
}

@Composable
private fun CuratedChip(
    look: StyleLook,
    jewel: Boolean,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = when {
        selected && jewel -> pal.inverted
        selected -> pal.inverted
        jewel -> Color.Transparent
        else -> pal.well
    }
    val fg = if (selected) pal.onInverted else if (jewel) pal.ink.copy(alpha = 0.78f) else pal.secondary
    Box(
        Modifier
            .clip(shape)
            .background(bg)
            .then(if (jewel && !selected) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            label,
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.5.sp,
                color = fg,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CuratedRunsSkeleton(look: StyleLook) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = look.metrics.margin, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (jewel) 10.dp else 0.dp),
    ) {
        repeat(6) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (jewel) 96.dp else 72.dp)
                    .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                    .background(pal.plate),
            )
        }
    }
}

@Composable
private fun CuratedRunList(
    look: StyleLook,
    jewel: Boolean,
    runs: List<GitHubApi.WorkflowRun>,
    onNavigateToUser: (String) -> Unit,
    onNavigateToWorkflowRun: (Long) -> Unit,
) {
    val pal = look.palette
    val listState = rememberRestorableListState(contentReady = runs.isNotEmpty())
    // Same "refresh jumps back to newest run" guard as the legacy list.
    var seenFirstId by rememberSaveable { mutableStateOf(0L) }
    var seenSize by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(runs.firstOrNull()?.id, runs.size) {
        val firstId = runs.firstOrNull()?.id ?: 0L
        if (seenFirstId != 0L && (firstId != seenFirstId || runs.size != seenSize)) {
            listState.scrollToItem(0)
        }
        seenFirstId = firstId
        seenSize = runs.size
    }

    if (jewel) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = look.metrics.margin,
                end = look.metrics.margin,
                top = 8.dp,
                bottom = look.metrics.bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(runs, key = { it.id }) { run ->
                JewelRunTile(look, run, onNavigateToUser, onNavigateToWorkflowRun)
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = look.metrics.margin,
                end = look.metrics.margin,
                top = 8.dp,
                bottom = look.metrics.bottomInset + 24.dp,
            ),
        ) {
            items(runs, key = { it.id }) { run ->
                InkRunRow(look, run, onNavigateToUser, onNavigateToWorkflowRun)
                if (run.id != runs.lastOrNull()?.id) Hairline(Modifier.fillMaxWidth(), pal.rule)
            }
        }
    }
}

@Composable
private fun InkRunRow(
    look: StyleLook,
    run: GitHubApi.WorkflowRun,
    onNavigateToUser: (String) -> Unit,
    onNavigateToWorkflowRun: (Long) -> Unit,
) {
    val pal = look.palette
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onNavigateToWorkflowRun(run.id) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RunStatusGlyph(look, run, size = 16)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            RunHeadline(look, run, onNavigateToUser)
            val commitMsg = run.displayTitle?.takeIf { it.isNotBlank() }
                ?: run.headCommit?.message?.substringBefore('\n')?.trim().orEmpty()
            if (commitMsg.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    commitMsg,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        color = pal.ink,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            RunMeta(look, run, onNavigateToUser)
        }
    }
}

@Composable
private fun JewelRunTile(
    look: StyleLook,
    run: GitHubApi.WorkflowRun,
    onNavigateToUser: (String) -> Unit,
    onNavigateToWorkflowRun: (Long) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val hue = if (jewel && pal.jewels.isNotEmpty()) pal.jewels[(run.id.hashCode() and 0x7fffffff) % pal.jewels.size] else pal.well
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(hue.copy(alpha = 0.22f))
            .clickable { onNavigateToWorkflowRun(run.id) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RunStatusGlyph(look, run, size = 15)
            Spacer(Modifier.width(8.dp))
            RunHeadline(look, run, onNavigateToUser, modifier = Modifier.weight(1f))
        }
        val commitMsg = run.displayTitle?.takeIf { it.isNotBlank() }
            ?: run.headCommit?.message?.substringBefore('\n')?.trim().orEmpty()
        if (commitMsg.isNotEmpty()) {
            Text(
                commitMsg,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    color = pal.ink,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RunMeta(look, run, onNavigateToUser)
    }
}

@Composable
private fun RunStatusGlyph(look: StyleLook, run: GitHubApi.WorkflowRun, size: Int) {
    val pal = look.palette
    val sem = semanticColors()
    val color = when (run.conclusion) {
        "success" -> sem.success
        "failure", "cancelled", "timed_out" -> sem.danger
        else -> if (run.status == "in_progress" || run.status == "queued") pal.accent else pal.tertiary
    }
    Text(
        conclusionBadge(run),
        style = TextStyle(
            fontFamily = LexendFamily,
            fontWeight = FontWeight.Bold,
            fontSize = size.sp,
            color = color,
        ),
        maxLines = 1,
    )
}

@Composable
private fun RunHeadline(
    look: StyleLook,
    run: GitHubApi.WorkflowRun,
    onNavigateToUser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val wfName = run.name.ifBlank {
        run.path?.substringAfterLast('/')?.removeSuffix(".yml") ?: (run.event ?: "")
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            wfName,
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = if (jewel) pal.accent else pal.ink,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        run.event?.let {
            Text(
                eventLabel(it),
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    color = pal.tertiary,
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        run.headSha?.take(7)?.let { sha ->
            Spacer(Modifier.width(8.dp))
            MonoLabel(sha, pal.secondary, size = 10)
        }
    }
}

@Composable
private fun RunMeta(look: StyleLook, run: GitHubApi.WorkflowRun, onNavigateToUser: (String) -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(verticalAlignment = Alignment.CenterVertically) {
        val branch = run.headBranch?.takeIf { it.isNotBlank() }
        if (branch != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(look.shape.pill))
                    .background(if (jewel) Color.Black.copy(alpha = 0.22f) else pal.well)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    branch,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = pal.secondary,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        val actor = run.actor
        if (actor != null) {
            PhAsyncImage(
                model = actor.avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .clickable { onNavigateToUser(actor.login) },
            )
            Spacer(Modifier.width(4.dp))
            Text(
                actor.login,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    color = pal.secondary,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onNavigateToUser(actor.login) },
            )
            Spacer(Modifier.width(6.dp))
        }
        Spacer(Modifier.weight(1f))
        val parts = buildList {
            run.createdAt?.let { add(formatDateTime(it)) }
            formatDuration(run.runStartedAt, run.updatedAt)?.let { add(it) }
        }
        if (parts.isNotEmpty()) {
            MonoLabel(parts.joinToString(" · "), pal.tertiary, size = 10)
        }
    }
}
