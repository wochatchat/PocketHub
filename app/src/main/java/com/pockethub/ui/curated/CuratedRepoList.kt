package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.model.Issue
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.repo.IssueStateFilter
import com.pockethub.ui.repo.PRStateFilter
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.semanticColors
import com.pockethub.ui.components.Haptics

/** Shared curated shell for the repo Issues and Pulls tabs. */
@Composable
private fun CuratedListShell(
    look: StyleLook,
    jewel: Boolean,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(look.palette.canvas)) {
        header()
        content()
    }
}

@Composable
private fun CuratedFilterChips(
    look: StyleLook,
    jewel: Boolean,
    labels: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val pill = RoundedCornerShape(look.shape.pill)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { i, (label, selected) ->
            val bg = when {
                jewel && selected -> pal.ink
                jewel -> Color.Transparent
                selected -> pal.ink
                else -> pal.well
            }
            val fg = when {
                selected && jewel -> pal.canvas
                selected -> pal.canvas
                jewel -> pal.ink.copy(alpha = 0.72f)
                else -> pal.secondary
            }
            Text(
                label,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 12.sp,
                    color = fg,
                ),
                modifier = Modifier
                    .clip(pill)
                    .background(bg)
                    .then(if (jewel && !selected) Modifier.border(1.dp, pal.rule, pill) else Modifier)
                    .clickable { Haptics.tick(view); onSelect(i) }
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun CuratedIssueSearchField(
    look: StyleLook,
    jewel: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = if (jewel) Color.Transparent else pal.plate
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin, vertical = 6.dp)
            .clip(shape)
            .background(bg)
            .then(
                when {
                    jewel -> Modifier.border(1.dp, pal.rule, shape)
                    else -> Modifier.border(1.dp, pal.rule, shape)
                }
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = pal.secondary,
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    stringResource(R.string.issue_search_placeholder),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.tertiary),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.ink),
                cursorBrush = SolidColor(if (jewel) pal.accent else pal.ink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Outlined.Close,
                contentDescription = stringResource(R.string.action_clear),
                modifier = Modifier.size(16.dp).clip(CircleShape).clickable { onValueChange("") },
                tint = pal.secondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CuratedIssuesTab(
    look: StyleLook,
    issues: List<Issue>,
    stateFilter: IssueStateFilter,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    onSelectFilter: (IssueStateFilter) -> Unit,
    onLoadMore: () -> Unit,
    onClick: (Int) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
) {
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val pal = look.palette
    val filters = listOf(
        IssueStateFilter.OPEN to stringResource(R.string.issue_state_open),
        IssueStateFilter.CLOSED to stringResource(R.string.issue_state_closed),
        IssueStateFilter.ALL to stringResource(R.string.issue_state_all),
    )

    var searchInput by rememberSaveable { mutableStateOf(searchQuery) }
    LaunchedEffect(searchInput) {
        if (searchInput.trim() == searchQuery) return@LaunchedEffect
        kotlinx.coroutines.delay(350)
        onSearchQueryChange(searchInput.trim())
    }
    LaunchedEffect(searchQuery) {
        if (searchQuery != searchInput.trim()) searchInput = searchQuery
    }

    val listState = rememberRestorableListState(contentReady = issues.isNotEmpty())
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && issues.isNotEmpty()) onLoadMore()
    }

    CuratedListShell(look, jewel, header = {
        CuratedIssueSearchField(look, jewel, searchInput) { searchInput = it }
        CuratedFilterChips(
            look = look,
            jewel = jewel,
            labels = filters.map { it.second to (stateFilter == it.first) },
        ) { index -> onSelectFilter(filters[index].first) }
    }) {
        when {
            isLoading && issues.isEmpty() -> {
                CuratedListSkeleton(look, jewel, rows = 8)
            }
            issues.isEmpty() -> {
                val activeQuery = searchQuery.trim()
                val message = if (activeQuery.isNotEmpty()) {
                    stringResource(R.string.issue_search_empty, activeQuery)
                } else when (stateFilter) {
                    IssueStateFilter.OPEN -> stringResource(R.string.no_open_issues)
                    IssueStateFilter.CLOSED -> stringResource(R.string.no_closed_issues)
                    IssueStateFilter.ALL -> stringResource(R.string.no_issues)
                }
                CuratedListMessage(look = look, jewel = jewel, message = message)
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = look.metrics.margin,
                        end = look.metrics.margin,
                        top = 4.dp,
                        bottom = look.metrics.bottomInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (jewel) 10.dp else 0.dp),
                ) {
                    items(issues, key = { it.id }) { issue ->
                        CuratedIssueRow(
                            look = look,
                            jewel = jewel,
                            issue = issue,
                            onClick = onClick,
                            onNavigateToUser = onNavigateToUser,
                        )
                    }
                    if (isLoadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    Modifier.size(24.dp),
                                    color = if (jewel) pal.accent else pal.ink,
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CuratedIssueRow(
    look: StyleLook,
    jewel: Boolean,
    issue: Issue,
    onClick: (Int) -> Unit,
    onNavigateToUser: (String) -> Unit,
) {
    val pal = look.palette
    val sem = semanticColors()
    val view = LocalView.current
    val stateColor = if (issue.state == "open") sem.success else sem.neutral
    val stateLabel = if (issue.state == "open") {
        stringResource(R.string.issue_state_open)
    } else {
        stringResource(R.string.issue_state_closed)
    }
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (jewel) {
                        Modifier
                            .background(pal.jewels[(issue.number and 0x7fffffff) % pal.jewels.size].copy(alpha = 0.22f), shape)
                    } else {
                        Modifier.background(pal.plate, shape).border(1.dp, pal.rule, shape)
                    }
                )
                .clip(shape)
                .clickable { Haptics.tick(view); onClick(issue.number) }
                .padding(horizontal = 14.dp, vertical = if (jewel) 14.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(stateColor),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    issue.title,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        color = pal.ink,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                Modifier.padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val user = issue.user
                if (user != null) {
                    PhAsyncImage(
                        model = user.avatarUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .clickable { onNavigateToUser(user.login) },
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        user.login,
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = pal.secondary,
                        ),
                        modifier = Modifier.clickable { onNavigateToUser(user.login) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                MonoLabel(
                    stringResource(R.string.issue_meta, issue.number, issue.comments),
                    color = pal.secondary,
                    size = 10,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stateLabel,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = stateColor,
                    ),
                    maxLines = 1,
                )
            }
            if (issue.labels.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(start = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    issue.labels.take(5).forEach { label ->
                        val hue = label.name.hashCode().let { (it xor (it ushr 16)) and 0x7fffffff }
                        val dot = if (jewel && pal.jewels.isNotEmpty()) pal.jewels[hue % pal.jewels.size] else pal.tertiary
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(look.shape.pill))
                                .background(if (jewel) Color.Transparent else pal.well)
                                .then(
                                    if (jewel) Modifier.border(1.dp, pal.rule, RoundedCornerShape(look.shape.pill)) else Modifier
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                label.name,
                                style = TextStyle(
                                    fontFamily = LexendFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = pal.ink.copy(alpha = 0.85f),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (!jewel) {
            Hairline(Modifier.fillMaxWidth().padding(top = 1.dp), pal.rule)
        }
    }
}

@Composable
internal fun CuratedPullsTab(
    look: StyleLook,
    pulls: List<Issue>,
    stateFilter: PRStateFilter,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    onSelectFilter: (PRStateFilter) -> Unit,
    onLoadMore: () -> Unit,
    onClick: (Int) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
) {
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val pal = look.palette
    val filters = listOf(
        PRStateFilter.OPEN to stringResource(R.string.issue_state_open),
        PRStateFilter.CLOSED to stringResource(R.string.issue_state_closed),
        PRStateFilter.MERGED to stringResource(R.string.pr_state_merged),
        PRStateFilter.ALL to stringResource(R.string.issue_state_all),
    )

    val listState = rememberRestorableListState(contentReady = pulls.isNotEmpty())
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && pulls.isNotEmpty()) onLoadMore()
    }

    CuratedListShell(look, jewel, header = {
        CuratedFilterChips(
            look = look,
            jewel = jewel,
            labels = filters.map { it.second to (stateFilter == it.first) },
        ) { index -> onSelectFilter(filters[index].first) }
    }) {
        when {
            isLoading && pulls.isEmpty() -> CuratedListSkeleton(look, jewel, rows = 8)
            pulls.isEmpty() -> {
                val message = when (stateFilter) {
                    PRStateFilter.OPEN -> stringResource(R.string.no_open_prs)
                    PRStateFilter.CLOSED -> stringResource(R.string.no_closed_prs)
                    PRStateFilter.MERGED -> stringResource(R.string.no_merged_prs)
                    PRStateFilter.ALL -> stringResource(R.string.no_prs)
                }
                CuratedListMessage(look = look, jewel = jewel, message = message)
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = look.metrics.margin,
                        end = look.metrics.margin,
                        top = 4.dp,
                        bottom = look.metrics.bottomInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (jewel) 10.dp else 0.dp),
                ) {
                    items(pulls, key = { it.id }) { pr ->
                        CuratedPullRow(
                            look = look,
                            jewel = jewel,
                            pr = pr,
                            onClick = onClick,
                            onNavigateToUser = onNavigateToUser,
                        )
                    }
                    if (isLoadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    Modifier.size(24.dp),
                                    color = if (jewel) pal.accent else pal.ink,
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CuratedPullRow(
    look: StyleLook,
    jewel: Boolean,
    pr: Issue,
    onClick: (Int) -> Unit,
    onNavigateToUser: (String) -> Unit,
) {
    val pal = look.palette
    val sem = semanticColors()
    val view = LocalView.current
    val stateColor = when {
        pr.state == "open" -> sem.success
        pr.isMerged -> sem.merged
        else -> sem.danger
    }
    val stateLabel = when {
        pr.isMerged -> stringResource(R.string.pr_state_merged)
        pr.state == "open" -> stringResource(R.string.issue_state_open)
        else -> stringResource(R.string.issue_state_closed)
    }
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (jewel) {
                        Modifier
                            .background(pal.jewels[(pr.number and 0x7fffffff) % pal.jewels.size].copy(alpha = 0.22f), shape)
                    } else {
                        Modifier.background(pal.plate, shape).border(1.dp, pal.rule, shape)
                    }
                )
                .clip(shape)
                .clickable { Haptics.tick(view); onClick(pr.number) }
                .padding(horizontal = 14.dp, vertical = if (jewel) 14.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(stateColor),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    pr.title,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        color = pal.ink,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                Modifier.padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val user = pr.user
                if (user != null) {
                    PhAsyncImage(
                        model = user.avatarUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .clickable { onNavigateToUser(user.login) },
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        user.login,
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = pal.secondary,
                        ),
                        modifier = Modifier.clickable { onNavigateToUser(user.login) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                MonoLabel(
                    stringResource(R.string.issue_meta, pr.number, pr.comments),
                    color = pal.secondary,
                    size = 10,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stateLabel,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = stateColor,
                    ),
                    maxLines = 1,
                )
            }
        }
        if (!jewel) {
            Hairline(Modifier.fillMaxWidth().padding(top = 1.dp), pal.rule)
        }
    }
}

/** Shimmer-less skeleton rows in the curated plate language. */
@Composable
private fun CuratedListSkeleton(look: StyleLook, jewel: Boolean, rows: Int) {
    val pal = look.palette
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(
        Modifier.fillMaxSize().padding(horizontal = look.metrics.margin),
        verticalArrangement = Arrangement.spacedBy(if (jewel) 10.dp else 8.dp),
    ) {
        repeat(rows) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (jewel) {
                            Modifier.background(pal.jewels[it % pal.jewels.size].copy(alpha = 0.16f), shape)
                        } else {
                            Modifier.background(pal.plate, shape).border(1.dp, pal.rule, shape)
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(Modifier.fillMaxWidth(0.8f).height(13.dp).clip(RoundedCornerShape(4.dp)).background(pal.rule))
                Box(Modifier.fillMaxWidth(0.45f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(pal.rule.copy(alpha = 0.6f)))
            }
        }
    }
}

@Composable
private fun CuratedListMessage(look: StyleLook, jewel: Boolean, message: String) {
    val pal = look.palette
    Box(Modifier.fillMaxSize().padding(horizontal = look.metrics.margin), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                .background(if (jewel) pal.plate else pal.well)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                message,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = pal.secondary,
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
