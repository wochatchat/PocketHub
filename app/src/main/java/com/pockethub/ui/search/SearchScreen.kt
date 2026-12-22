package com.pockethub.ui.search

import com.pockethub.R

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.material.icons.outlined.SearchOff
import com.pockethub.ui.components.EmptyState
import com.pockethub.ui.components.ErrorState
import com.pockethub.ui.components.LoadingFooter

@Composable
private fun searchTabLabel(tab: SearchTab): String = when (tab) {
    SearchTab.REPOS  -> stringResource(R.string.search_tab_repos)
    SearchTab.USERS  -> stringResource(R.string.search_tab_users)
    SearchTab.CODE   -> stringResource(R.string.search_tab_code)
    SearchTab.ISSUES -> stringResource(R.string.search_tab_issues)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    initialQuery: String = "",
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    onNavigateToIssue: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToPR: (String, String, Int) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    vm: SearchViewModel = hiltViewModel(),
) {
    // Auto-focus the search field when the screen opens
    val focusRequester = remember { FocusRequester() }

    // Own editor state here so selection and IME composition survive updates;
    // only the text is forwarded to the ViewModel for search requests.
    var queryInput by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = vm.query.value.ifBlank { initialQuery }
        mutableStateOf(TextFieldValue(text, selection = TextRange(text.length)))
    }
    LaunchedEffect(Unit) {
        // Seed route text or a saved editor into a newly created ViewModel.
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

    val listState = com.pockethub.ui.components.rememberRestorableListState(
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

    Column(Modifier.fillMaxSize()) {
        // Search bar
        // 方案 D 7.3 液态搜索栏：聚焦时输入框从圆角胶囊"融化"成全宽条
        // （圆角 24dp→8dp、背景浮起一层极光描边），失焦回落。宽度本身
        // 不动，避免逐帧改布局属性；动画只碰 clip 形状与绘制层。
        val searchInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val searchFocused by searchInteraction.collectIsFocusedAsState()
        val reduceMotionSearch = com.pockethub.ui.theme.LocalReduceMotion.current
        val cornerExpanded by androidx.compose.animation.core.animateDpAsState(
            targetValue = when {
                reduceMotionSearch -> 8.dp
                searchFocused || queryInput.text.isNotBlank() -> 8.dp
                else -> 24.dp
            },
            animationSpec = if (reduceMotionSearch) {
                androidx.compose.animation.core.snap()
            } else {
                androidx.compose.animation.core.tween(260, easing = com.pockethub.ui.theme.PhEasing.Emphasized)
            },
            label = "search_corner_morph",
        )
        TopAppBar(
            title = {
                TextField(
                    value = queryInput,
                    onValueChange = {
                        queryInput = it
                        vm.query.value = it.text
                    },
                    placeholder = { Text(stringResource(R.string.search_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .clip(RoundedCornerShape(cornerExpanded)),
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                    trailingIcon = {
                        IconButton(onClick = { vm.search() }) { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.action_search)) }
                    },
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
            },
        )

        // Tab selector
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            SearchTab.entries.forEachIndexed { idx, current ->
                SegmentedButton(
                    selected = tab == current,
                    onClick = { vm.switchTab(current) },
                    shape = SegmentedButtonDefaults.itemShape(idx, SearchTab.entries.size),
                    label = { Text(searchTabLabel(current)) },
                )
            }
        }

        // Per-tab filter row.
        when (tab) {
            SearchTab.REPOS -> RepoFilterRow(vm)
            SearchTab.USERS -> UsersFilterRow(vm)
            SearchTab.CODE -> CodeFilterRow(vm)
            SearchTab.ISSUES -> IssuesFilterRow(vm)
        }

        val hasResults = when (tab) {
            SearchTab.REPOS -> repos.isNotEmpty()
            SearchTab.USERS -> users.isNotEmpty()
            SearchTab.CODE -> code.isNotEmpty()
            SearchTab.ISSUES -> issues.isNotEmpty()
        }

        // Full-screen loading only when this tab has nothing to show yet; otherwise
        // keep stale results visible with a footer spinner (no flicker). The same
        // container also makes a search result page refreshable without changing
        // the active query or filter state.
        com.pockethub.ui.components.RefreshContainer(
            isRefreshing = isLoading,
            onRefresh = { if (searchedQuery.isNotBlank()) vm.search() },
            modifier = Modifier.weight(1f),
        ) {
            when {
                isLoading && !hasResults -> {
                    com.pockethub.ui.components.SkeletonList(Modifier.fillMaxSize(), rows = 9)
                }
                error != null && !hasResults -> {
                    ErrorState(message = error!!, onRetry = { vm.search() })
                }
                searchedQuery.isBlank() -> {
                    EmptyState(
                        icon = androidx.compose.material.icons.Icons.Outlined.Search,
                        title = stringResource(R.string.search_initial_hint),
                    )
                }
                !hasResults -> {
                    EmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.search_results_empty, searchedQuery),
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (tab) {
                            SearchTab.REPOS -> repoItems(repos, onNavigateToRepo, onNavigateToUser)
                            SearchTab.USERS -> userItems(users, onNavigateToUser)
                            SearchTab.CODE -> codeItems(code, onNavigateToRepo)
                            SearchTab.ISSUES -> issueItems(issues, onNavigateToIssue, onNavigateToPR)
                        }
                        if (error != null) {
                            item(key = "error-banner") {
                                Text(
                                    text = error!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                )
                            }
                        }
                        // Footer spinner is for *pagination* only. A pull-to-refresh
                        // already shows the top indicator — showing this footer too
                        // was the double-spinner bug.
                        if (isLoadingMore) {
                            item(key = "loading-footer") { LoadingFooter() }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Repos-tab sort + language filter row. Sort is a 4-choice chip row (Best /
 * Stars / Forks / Updated). Language uses curated one-tap chips plus an
 * interactive "Custom…" filter — explicitly button-driven, not a search box.
 * The chosen language is appended to the query as the `language:` qualifier.
 */
