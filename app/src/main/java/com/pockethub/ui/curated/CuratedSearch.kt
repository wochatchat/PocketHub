package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.model.Issue
import com.pockethub.data.model.Repository
import com.pockethub.data.model.User
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.ErrorState
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.LoadingFooter
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.RefreshContainer
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.search.CodeFilterRow
import com.pockethub.ui.search.IssuesFilterRow
import com.pockethub.ui.search.RepoFilterRow
import com.pockethub.ui.search.SearchTab
import com.pockethub.ui.search.SearchViewModel
import com.pockethub.ui.search.UsersFilterRow
import com.pockethub.ui.search.issueOwnerRepo
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.currentStyleLook
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated search screen (redesign v2) — the same [SearchViewModel] and the
 * same per-tab filter rows as the legacy screen; only the chrome, the tab
 * strip, the history list and the result rows are restyled.
 *
 * Ink & Stone: paper canvas, black "Search" display title, a white search
 * well with a black capsule submit button, a black segmented tab pill and
 * white result plates with a rank numeral.
 * Jewel Serif Night: black canvas, serif headline with the query in a jewel
 * colour, one white capsule tab strip (black selected capsule), and jewel
 * tiles whose hue rotates per row with a corner blob.
 */
@Composable
fun CuratedSearchScreen(
    vm: SearchViewModel,
    look: StyleLook,
    initialQuery: String,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onBack: () -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val focusRequester = remember { FocusRequester() }

    // Mirrors the legacy editor state: selection/IME composition survive
    // recomposition, only the text reaches the ViewModel.
    var queryInput by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = vm.query.value.ifBlank { initialQuery }
        mutableStateOf(TextFieldValue(text, selection = TextRange(text.length)))
    }
    LaunchedEffect(Unit) {
        if (queryInput.text.isNotBlank() && vm.query.value.isBlank()) {
            vm.query.value = queryInput.text
            vm.search()
        }
        focusRequester.requestFocus()
    }

    val tab by vm.currentTab.collectAsStateWithLifecycle()
    val repos by vm.repos.collectAsStateWithLifecycle()
    val users by vm.users.collectAsStateWithLifecycle()
    val code by vm.code.collectAsStateWithLifecycle()
    val issues by vm.issues.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val isLoadingMore by vm.isLoadingMore.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val searchedQuery by vm.searchedQuery.collectAsStateWithLifecycle()
    val history by vm.searchHistory.collectAsStateWithLifecycle()
    val isGuest = LocalGuestMode.current

    val visibleTabs = remember(isGuest) {
        if (isGuest) SearchTab.entries.filter { it != SearchTab.CODE } else SearchTab.entries
    }
    val listState = rememberRestorableListState(
        contentReady = repos.isNotEmpty() || users.isNotEmpty() || issues.isNotEmpty(),
    )
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore, tab) {
        if (shouldLoadMore && vm.canLoadMore(tab)) vm.loadMore()
    }

    val hasResults = when (tab) {
        SearchTab.REPOS -> repos.isNotEmpty()
        SearchTab.USERS -> users.isNotEmpty()
        SearchTab.CODE -> code.isNotEmpty()
        SearchTab.ISSUES -> issues.isNotEmpty()
    }

    LazyColumn(
        state = listState,
        // Edge-to-edge: pad for the IME and the gesture bar (this route has no
        // bottom capsule to do it for us).
        modifier = Modifier.fillMaxSize().background(pal.canvas)
            .imePadding().navigationBarsPadding(),
    ) {
        // Legacy filter rows render in the Material scheme, so they sit on a
        // plate matching the curated theme background (canvas for Ink, the
        // raised near-black surface for Jewel — this also keeps the invisible
        // search field Material draws behind the filter chips off the canvas).
        val filterBg = if (look.spec == StyleSpec.JewelSerifNight) Color(0xFF121212) else pal.canvas
        item(key = "cs_header") {
            Column(Modifier.statusBarsPadding().padding(horizontal = look.metrics.margin)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CuratedCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) {
                        Haptics.tick(view); onBack()
                    }
                    Spacer(Modifier.weight(1f))
                    Eyebrow(if (jewel) "showroom · search" else "field notes · search", pal.secondary)
                }
                Spacer(Modifier.height(if (jewel) 18.dp else 14.dp))
                if (jewel) {
                    JewelHeadline(
                        lead = "What are you ",
                        payload = if (queryInput.text.isBlank()) "hunting for?" else queryInput.text.trim(),
                        payloadColor = pal.jewels[1],
                        color = pal.ink,
                        size = 28,
                        maxLines = 2,
                    )
                } else {
                    InkDisplay(
                        text = stringResource(R.string.action_search),
                        color = pal.ink,
                        size = 32,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(64.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(InkBlue))
                }
                Spacer(Modifier.height(14.dp))
                CuratedSearchField(
                    look = look,
                    value = queryInput,
                    onValueChange = {
                        queryInput = it
                        vm.query.value = it.text
                    },
                    onSearch = { Haptics.tick(view); vm.search() },
                    modifier = Modifier.focusRequester(focusRequester),
                )
                Spacer(Modifier.height(14.dp))
                CuratedTabStrip(look, visibleTabs, tab, onPick = { Haptics.tick(view); vm.switchTab(it) })
                Spacer(Modifier.height(10.dp))
            }
        }

        // Filters keep their legacy rows (chips read the Material scheme), so
        // they sit on a small plate of their own in the curated canvas.
        item(key = "cs_filters") {
            Column(Modifier.fillMaxWidth().background(filterBg)) {
                when (tab) {
                    SearchTab.REPOS -> RepoFilterRow(vm)
                    SearchTab.USERS -> UsersFilterRow(vm)
                    SearchTab.CODE -> CodeFilterRow(vm)
                    SearchTab.ISSUES -> IssuesFilterRow(vm)
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        when {
            isLoading && !hasResults -> {
                item(key = "cs_loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = if (jewel) pal.jewels[0] else pal.inverted,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            error != null && !hasResults -> {
                item(key = "cs_error") {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp)) {
                        ErrorState(message = error!!, onRetry = { vm.search() })
                    }
                }
            }
            searchedQuery.isBlank() -> {
                if (history.isEmpty()) {
                    item(key = "cs_idle") {
                        CuratedSearchEmpty(look, Icons.Outlined.Search, stringResource(R.string.search_initial_hint))
                    }
                } else {
                    item(key = "cs_history_title") { CuratedHistoryTitle(look, onClear = { vm.clearSearchHistory() }) }
                    items(history, key = { "cs_h_$it" }) { q ->
                        CuratedHistoryRow(
                            look = look,
                            query = q,
                            onSelect = {
                                queryInput = TextFieldValue(q, selection = TextRange(q.length))
                                vm.submitSearch(q)
                            },
                            onDelete = { vm.removeSearchHistory(q) },
                        )
                    }
                }
            }
            !hasResults -> {
                item(key = "cs_none") {
                    CuratedSearchEmpty(look, Icons.Outlined.SearchOff, stringResource(R.string.search_results_empty, searchedQuery))
                }
            }
            else -> {
                when (tab) {
                    SearchTab.REPOS -> curatedRepoRows(look, repos, onNavigateToRepo)
                    SearchTab.USERS -> curatedUserRows(look, users, onNavigateToUser)
                    SearchTab.CODE -> curatedCodeRows(look, code, onNavigateToRepo)
                    SearchTab.ISSUES -> curatedIssueRows(look, issues, onNavigateToIssue, onNavigateToPR)
                }
                if (error != null) {
                    item(key = "cs_error_banner") {
                        Text(
                            text = error!!,
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = Color(0xFFD14343)),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 8.dp),
                        )
                    }
                }
                if (isLoadingMore) {
                    item(key = "cs_loading_more") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            LoadingFooter()
                        }
                    }
                }
            }
        }
        item(key = "cs_footer_gap") { Spacer(Modifier.height(28.dp)) }
    }
}

private val InkBlue = Color(0xFF2563EB)

// ── Header pieces ─────────────────────────────────────────────────────────────

/** Flat circular ghost button — well fill for Ink, hairline ring for Jewel. */
@Composable
private fun CuratedCircleButton(
    look: StyleLook,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color = look.palette.ink,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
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

@Composable
private fun CuratedSearchField(
    look: StyleLook,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val fieldShape = RoundedCornerShape(if (jewel) look.shape.hero else look.shape.pill)
        Row(
        modifier.fillMaxWidth()
            .background(pal.plate, fieldShape)
            .border(1.dp, if (jewel) pal.rule else Color.Transparent, fieldShape)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = pal.tertiary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.text.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                        fontSize = if (jewel) 16.sp else 14.sp,
                        color = pal.tertiary,
                    ),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontWeight = if (jewel) FontWeight.Medium else FontWeight.Medium,
                    fontSize = if (jewel) 17.sp else 15.sp,
                    color = pal.ink,
                ),
                cursorBrush = SolidColor(if (jewel) pal.jewels[0] else pal.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.text.isNotEmpty()) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onValueChange(TextFieldValue("")) },
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = pal.secondary, modifier = Modifier.size(16.dp))
            }
        }
        // The single submit capsule: black on Ink, jewel-coloured on Jewel.
        Box(
            Modifier.height(36.dp)
                .clip(RoundedCornerShape(if (jewel) 18.dp else look.shape.pill))
                .background(if (jewel) pal.jewels[0] else pal.inverted)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onSearch,
                )
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.action_search),
                style = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (jewel) Color.Black else pal.onInverted,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CuratedTabStrip(
    look: StyleLook,
    tabs: List<SearchTab>,
    selected: SearchTab,
    onPick: (SearchTab) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val stripShape = RoundedCornerShape(look.shape.pill)
    // Ink: black strip with a white selected capsule. Jewel: white strip (the
    // one white capsule on the page) with a black selected capsule.
    Row(
        Modifier.fillMaxWidth().background(pal.inverted, stripShape).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { item ->
            val isSel = item == selected
            val label = when (item) {
                SearchTab.REPOS -> stringResource(R.string.search_tab_repos)
                SearchTab.USERS -> stringResource(R.string.search_tab_users)
                SearchTab.CODE -> stringResource(R.string.search_tab_code)
                SearchTab.ISSUES -> stringResource(R.string.search_tab_issues)
            }
            val bg = when {
                jewel && isSel -> Color.Black
                jewel -> Color.Transparent
                isSel -> Color.White
                else -> Color.Transparent
            }
            val fg = when {
                jewel && isSel -> Color.White
                jewel -> pal.onInvertedSecondary
                isSel -> Color.Black
                else -> pal.onInvertedSecondary
            }
            Box(
                Modifier.weight(1f)
                    .clip(stripShape)
                    .background(bg, stripShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onPick(item) },
                    )
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                        fontSize = 13.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

// ── History ───────────────────────────────────────────────────────────────────

@Composable
private fun CuratedHistoryTitle(look: StyleLook, onClear: () -> Unit) {
    val pal = look.palette
    Row(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Eyebrow(stringResource(R.string.search_history_title), pal.ink)
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.search_history_hint),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
            )
        }
        Text(
            text = stringResource(R.string.search_history_clear),
            style = TextStyle(
                fontFamily = LexendFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (look.spec == StyleSpec.JewelSerifNight) pal.jewels[0] else InkBlue,
            ),
            modifier = Modifier.clip(RoundedCornerShape(look.shape.pill)).clickable(onClick = onClear).padding(8.dp),
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CuratedHistoryRow(look: StyleLook, query: String, onSelect: () -> Unit, onDelete: () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = look.metrics.margin, vertical = 3.dp)
            .clip(RoundedCornerShape(look.shape.tile))
            .background(if (jewel) pal.plate else Color.White)
            .combinedClickable(onClick = onSelect, onLongClick = onDelete)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = pal.tertiary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = query,
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = pal.ink,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ── Empty / skeleton ──────────────────────────────────────────────────────────

@Composable
private fun CuratedSearchEmpty(look: StyleLook, icon: androidx.compose.ui.graphics.vector.ImageVector, message: String) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(if (jewel) pal.plate else pal.well),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = pal.secondary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = pal.secondary,
            ),
        )
    }
}

// ── Result rows ───────────────────────────────────────────────────────────────

/**
 * Shared plate for one result row. Ink: flat white plate with a small rank
 * numeral on the left. Jewel: jewel-coloured tile (hue rotates per row) with a
 * corner blob pinned top-right.
 */
@Composable
private fun CuratedResultPlate(
    look: StyleLook,
    index: Int,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.tile)
    if (jewel) {
        val hue = pal.jewelAt(index)
        Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)) {
            Box(
                Modifier.fillMaxWidth()
                    .background(hue.copy(alpha = 0.20f), shape)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            ) { content() }
            if (look.blobs.isNotEmpty()) {
                CornerBlob(
                    style = look.blobAt(index),
                    size = 18.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 10.dp),
                )
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)
                .background(Color.White, shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonoLabel(
                text = (index + 1).toString().padStart(2, '0'),
                color = pal.tertiary,
                size = 11,
                modifier = Modifier.width(26.dp),
            )
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.curatedRepoRows(
    look: StyleLook,
    repos: List<Repository>,
    onNavigateToRepo: (String, String) -> Unit,
) {
    itemsIndexed(repos, key = { _, repo -> "cs_repo_${repo.id}" }) { idx, repo ->
        CuratedResultPlate(look, idx, onClick = { onNavigateToRepo(repo.owner.login, repo.name) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhAsyncImage(
                    model = repo.owner.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    CuratedRowTitle(look, "${repo.owner.login}/${repo.name}", maxLines = 1)
                    if (!repo.description.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = repo.description!!,
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = look.palette.secondary),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!repo.language.isNullOrBlank()) {
                            MonoLabel(repo.language!!, look.palette.tertiary, size = 10)
                            Spacer(Modifier.width(12.dp))
                        }
                        MonoLabel("★ ${curatedCount(repo.stars.toLong())}", look.palette.secondary, size = 10)
                        Spacer(Modifier.width(10.dp))
                        MonoLabel("⑂ ${curatedCount(repo.forks.toLong())}", look.palette.secondary, size = 10)
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.curatedUserRows(
    look: StyleLook,
    users: List<User>,
    onNavigateToUser: (String) -> Unit,
) {
    itemsIndexed(users, key = { _, user -> "cs_user_${user.login}" }) { idx, user ->
        CuratedResultPlate(look, idx, onClick = { onNavigateToUser(user.login) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhAsyncImage(
                    model = user.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    CuratedRowTitle(look, user.name ?: "@${user.login}", maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    MonoLabel("@${user.login}", look.palette.tertiary, size = 11)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.curatedCodeRows(
    look: StyleLook,
    code: List<GitHubApi.CodeSearchItem>,
    onNavigateToRepo: (String, String) -> Unit,
) {
    itemsIndexed(code, key = { _, item -> "cs_code_${item.htmlUrl.ifBlank { item.path }}" }) { idx, item ->
        // Same fallback as the legacy row: repository object → parse html_url.
        val slug = item.repository?.let { it.owner.login to it.name }
            ?: Regex("github\\.com/([^/]+)/([^/]+)/(?:blob|raw|tree)")
                .find(item.htmlUrl)
                ?.groupValues
                ?.let { g -> if (g.size >= 3) g[1] to g[2] else null }
        CuratedResultPlate(look, idx, onClick = slug?.let { (o, r) -> { onNavigateToRepo(o, r) } }) {
            Column {
                CuratedRowTitle(look, item.path, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                MonoLabel(
                    slug?.let { (o, r) -> "$o/$r" } ?: item.repository?.fullName.orEmpty().ifBlank { "—" },
                    look.palette.tertiary,
                    size = 11,
                )
            }
        }
    }
}

@Composable
private fun CuratedRowTitle(look: StyleLook, text: String, maxLines: Int) {
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Text(
        text = text,
        style = TextStyle(
            fontFamily = if (jewel) PlayfairFamily else LexendFamily,
            fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
            fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.SemiBold,
            fontSize = if (jewel) 16.sp else 14.sp,
            color = look.palette.ink,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.curatedIssueRows(
    look: StyleLook,
    issues: List<Issue>,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
) {
    itemsIndexed(issues, key = { _, issue -> "cs_issue_${issue.id}" }) { idx, issue ->
        val isPR = issue.pullRequest != null
        val repoSlug = issueOwnerRepo(issue)
        val repoLabel = repoSlug?.let { (o, r) -> "$o/$r" } ?: "—"
        val pal = look.palette
        CuratedResultPlate(look, idx, onClick = {
            repoSlug?.let { (owner, repo) ->
                if (isPR) onNavigateToPR(owner, repo, issue.number) else onNavigateToIssue(owner, repo, issue.number)
            }
        }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isPR) Icons.Outlined.Merge else Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = pal.secondary,
                    )
                    Spacer(Modifier.width(6.dp))
                    MonoLabel(
                        "#${issue.number} · ${issue.state}",
                        if (issue.state == "open") pal.accent else pal.tertiary,
                        size = 10,
                    )
                }
                Spacer(Modifier.height(4.dp))
                CuratedRowTitle(look, issue.title.ifBlank { "(no title)" }, maxLines = 2)
                Spacer(Modifier.height(3.dp))
                MonoLabel(repoLabel, pal.tertiary, size = 11)
            }
        }
    }
}
