package com.pockethub.ui.repo

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pockethub.R
import com.pockethub.data.model.Issue
import com.pockethub.data.model.Repository
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.RefreshContainer
import com.pockethub.ui.curated.CuratedRepoHeader
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.pockethub.ui.repo.loadMoreIssues
import com.pockethub.ui.repo.loadMorePulls
import com.pockethub.ui.repo.setWorkflowFilter
import com.pockethub.ui.download.DownloadViewModel
import com.pockethub.ui.markdown.LocalPagerPageActive
import com.pockethub.ui.theme.StyleLook
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.Icons

/**
 * Curated chrome host for the repo detail screen (redesign v2).
 *
 * The legacy [RepoDetailScreen] builds this same shell out of a Material
 * Scaffold; the curated styles only replace the chrome. Everything below the
 * tab strip — the pager, the tab composables, the pull-to-refresh wrapper and
 * all data pipes — is the same code, so behaviour does not fork.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CuratedRepoChrome(
    look: StyleLook,
    owner: String,
    repo: String,
    vm: RepoDetailViewModel,
    repoData: Repository?,
    isStarred: Boolean,
    isForking: Boolean,
    isPinned: Boolean,
    canDelete: Boolean,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onNavigateToIssue: (Int) -> Unit,
    onNavigateToPR: (Int) -> Unit,
    onNavigateToCommit: (String) -> Unit,
    onNavigateToCreateIssue: (String, String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToRepoTab: (String, String, String?) -> Unit,
    onNavigateToFile: (String, String, String, String?) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToIssueFull: (String, String, Int) -> Unit,
    onNavigateToPRFull: (String, String, Int) -> Unit,
    onNavigateToSearch: (String) -> Unit,
    onNavigateToDownloads: (String) -> Unit,
    onNavigateToWorkflowRun: (Long) -> Unit,
    downloadVm: DownloadViewModel,
    codeBrowserVm: CodeBrowserViewModel,
    readme: String?,
    isLoadingReadme: Boolean,
    readmeMissing: Boolean,
    translatedReadme: String?,
    showTranslated: Boolean,
    isTranslating: Boolean,
    translateTarget: String?,
    onToggleTranslation: () -> Unit,
    issues: List<Issue>,
    pulls: List<Issue>,
    releases: List<GitHubApi.Release>,
    workflowRuns: List<GitHubApi.WorkflowRun>,
    workflows: List<GitHubApi.Workflow>,
    branches: List<GitHubApi.Branch>,
    commitsRefreshTick: Int,
    codeBrowserRef: String?,
    isLoading: Boolean,
    issueStateFilter: IssueStateFilter,
    issueSearchQuery: String,
    prStateFilter: PRStateFilter,
    isLoadingPulls: Boolean,
    isLoadingMorePulls: Boolean,
    isLoadingMoreIssues: Boolean,
    isLoadingIssues: Boolean,
    isLoadingReleases: Boolean,
    canManageReleases: Boolean,
    isDeletingRelease: Boolean,
    isLoadingWorkflowRuns: Boolean,
    workflowFilterId: Long?,
    workflowFilterBranch: String?,
    error: String?,
    isWatching: Boolean,
    onTogglePin: () -> Unit,
    onToggleWatch: () -> Unit,
    onFork: () -> Unit,
    onToggleVisibility: () -> Unit,
    onDelete: () -> Unit,
    onDispatchClick: () -> Unit,
    guardCreateIssue: () -> Unit,
) {
    val tabs = RepoTab.entries
    val tabLabels = listOf(
        stringResource(R.string.tab_overview),
        stringResource(R.string.tab_code),
        stringResource(R.string.tab_issues),
        stringResource(R.string.tab_prs),
        stringResource(R.string.tab_releases),
        stringResource(R.string.tab_commits),
        stringResource(R.string.tab_workflows),
    )
    val current by vm.currentTab.collectAsState()
    val pagerState = rememberPagerState(initialPage = tabs.indexOf(current), pageCount = { tabs.size })
    val context = LocalContext.current

    LaunchedEffect(current) {
        val target = tabs.indexOf(current)
        if (target >= 0 && pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val newTab = tabs[page]
            if (vm.currentTab.value != newTab) vm.currentTab.value = newTab
        }
    }

    val linkHandler = rememberMarkdownLinkHandler(
        owner, repo, onNavigateToRepo, onNavigateToRepoTab, onNavigateToFile, onNavigateToUser,
        onNavigateToIssue, onNavigateToIssueFull, onNavigateToPRFull, onNavigateToCommit,
        onNavigateToWorkflowRun, onNavigateToCreateIssue, downloadVm = downloadVm,
        onNavigateToDownloads = onNavigateToDownloads,
        onSameRepoTab = { target ->
            RepoTab.entries.firstOrNull { it.name.equals(target.name, ignoreCase = true) }
                ?.let { vm.currentTab.value = it }
        },
    )

    // Collapsing masthead (CollapsingToolbarLayout behaviour): the scroll delta
    // is consumed here while the masthead slides away, and the same delta
    // brings it back once the user scrolls the other way. Consuming in
    // onPreScroll (outermost first) also keeps pull-to-refresh from stealing
    // the downward drag while the masthead is collapsed.
    val headerCollapse = remember { com.pockethub.ui.curated.CollapsingHeaderState() }
    val headerScroll = remember(headerCollapse) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                val max = headerCollapse.expandedHeightPx
                if (max <= 0f || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
                val old = headerCollapse.collapsedPx
                // available.y < 0 == scrolling forward: collapse the masthead.
                val next = (old - available.y).coerceIn(0f, max)
                headerCollapse.collapsedPx = next
                return androidx.compose.ui.geometry.Offset(0f, -(next - old))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().nestedScroll(headerScroll),
    ) {
        CuratedRepoHeader(
            look = look,
            owner = owner,
            repo = repo,
            data = repoData,
            isStarred = isStarred,
            isForking = isForking,
            isPinned = isPinned,
            isWatching = isWatching,
            canDelete = canDelete,
            isBusy = isBusy,
            tabs = tabLabels,
            selectedIndex = tabs.indexOf(current),
            onSelectTab = { vm.currentTab.value = tabs[it] },
            onBack = onBack,
            onTogglePin = onTogglePin,
            onToggleWatch = onToggleWatch,
            onToggleStar = { vm.toggleStar(owner, repo) },
            onFork = onFork,
            onShare = onShare,
            onToggleVisibility = onToggleVisibility,
            onDelete = onDelete,
            onTopicClick = { topic -> onNavigateToSearch(topic) },
            onNavigateToRepo = onNavigateToRepo,
            onLinkClick = linkHandler,
            collapse = headerCollapse,
        )

        if (error != null && current != RepoTab.OVERVIEW) {
            Text(
                text = com.pockethub.util.guestErrorMessage(error, fallback = error),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        val isRefreshing by vm.isRefreshing.collectAsState()
        RefreshContainer(
            isRefreshing = isRefreshing,
            onRefresh = { vm.refreshCurrentTab(owner, repo) },
            modifier = Modifier.weight(1f),
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                CompositionLocalProvider(LocalPagerPageActive provides (pagerState.currentPage == page)) {
                    when (tabs[page]) {
                        RepoTab.OVERVIEW -> com.pockethub.ui.curated.CuratedRepoOverview(
                            look = look,
                            owner = owner,
                            repo = repo,
                            repoData = repoData,
                            readme = readme,
                            isLoading = isLoading,
                            isLoadingReadme = isLoadingReadme,
                            readmeMissing = readmeMissing,
                            translatedReadme = translatedReadme,
                            showTranslated = showTranslated,
                            isTranslating = isTranslating,
                            translateTarget = translateTarget,
                            onToggleTranslation = onToggleTranslation,
                            onTopicClick = { topic -> onNavigateToSearch(topic) },
                            onNavigateToRepo = onNavigateToRepo,
                            onLinkClick = linkHandler,
                        )
                        RepoTab.CODE -> CodeTab(
                            owner = owner,
                            repo = repo,
                            defaultBranch = repoData?.defaultBranch,
                            vm = codeBrowserVm,
                            onOpenInBrowser = {
                                val url = "https://github.com/$owner/$repo/tree/${repoData?.defaultBranch ?: "main"}"
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                            downloadVm = downloadVm,
                            onNavigateToDownloads = onNavigateToDownloads,
                        )
                        RepoTab.ISSUES -> com.pockethub.ui.curated.CuratedIssuesTab(
                            look = look,
                            issues = issues,
                            stateFilter = issueStateFilter,
                            isLoading = isLoadingIssues,
                            isLoadingMore = isLoadingMoreIssues,
                            onSelectFilter = { filter -> vm.setIssueStateFilter(owner, repo, filter) },
                            onLoadMore = { vm.loadMoreIssues(owner, repo) },
                            onClick = onNavigateToIssue,
                            onNavigateToUser = onNavigateToUser,
                            searchQuery = issueSearchQuery,
                            onSearchQueryChange = { q -> vm.setIssueSearchQuery(owner, repo, q) },
                        )
                        RepoTab.PRS -> com.pockethub.ui.curated.CuratedPullsTab(
                            look = look,
                            pulls = pulls,
                            stateFilter = prStateFilter,
                            isLoading = isLoadingPulls,
                            isLoadingMore = isLoadingMorePulls,
                            onSelectFilter = { filter -> vm.setPrStateFilter(owner, repo, filter) },
                            onLoadMore = { vm.loadMorePulls(owner, repo) },
                            onClick = onNavigateToPR,
                            onNavigateToUser = onNavigateToUser,
                        )
                        RepoTab.RELEASES -> com.pockethub.ui.curated.CuratedReleasesTab(
                            look = look,
                            releases = releases,
                            repoContext = "$owner/$repo",
                            defaultBranch = repoData?.defaultBranch,
                            canDelete = canManageReleases,
                            isDeletingRelease = isDeletingRelease,
                            isLoading = isLoadingReleases,
                            onLinkClick = linkHandler,
                            onNavigateToUser = onNavigateToUser,
                            onDownloadAsset = { asset ->
                                if (asset.name.lowercase().endsWith(".apk")) {
                                    downloadVm.installWhenDone(asset.browserDownloadUrl)
                                }
                                downloadVm.enqueue(
                                    com.pockethub.data.download.DownloadManager.EnqueueRequest(
                                        url = asset.browserDownloadUrl,
                                        fileName = asset.name,
                                        contentType = guessAssetMime(asset.name),
                                        sizeBytes = asset.size,
                                        repoKey = "$owner/$repo",
                                        releaseTag = "",
                                    ),
                                )
                                onNavigateToDownloads("active")
                            },
                            onDeleteRelease = { releaseId -> vm.deleteRelease(owner, repo, releaseId) },
                        )
                        RepoTab.COMMITS -> com.pockethub.ui.curated.CuratedCommitsTab(
                            look = look,
                            owner = owner,
                            repo = repo,
                            refreshTick = commitsRefreshTick,
                            ref = codeBrowserRef,
                            onNavigateToUser = onNavigateToUser,
                            onCommitClick = onNavigateToCommit,
                        )
                        RepoTab.WORKFLOWS -> com.pockethub.ui.curated.CuratedWorkflowsTab(
                            look = look,
                            runs = workflowRuns,
                            isLoading = isLoadingWorkflowRuns,
                            workflows = workflows,
                            branches = branches,
                            selectedWorkflowId = workflowFilterId,
                            selectedBranch = workflowFilterBranch,
                            onFilterChange = { wfId, branch -> vm.setWorkflowFilter(owner, repo, wfId, branch) },
                            onNavigateToUser = onNavigateToUser,
                            onNavigateToWorkflowRun = onNavigateToWorkflowRun,
                        )
                    }
                }
            }
        }
    }
    CuratedRepoFab(
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd),
        look = look,
        tab = current,
        onShare = onShare,
        onCreateIssue = guardCreateIssue,
        onDownloads = onNavigateToDownloads,
        onDispatch = onDispatchClick,
    )
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 12.dp),
    )
    }
}

@Composable
private fun CuratedRepoFab(
    modifier: Modifier,
    look: StyleLook,
    tab: RepoTab,
    onShare: () -> Unit,
    onCreateIssue: () -> Unit,
    onDownloads: (String) -> Unit,
    onDispatch: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == com.pockethub.ui.theme.StyleSpec.JewelSerifNight
    val label: String
    val icon: androidx.compose.ui.graphics.vector.ImageVector
    val onClick: () -> Unit
    when (tab) {
        RepoTab.OVERVIEW -> {
            onClick = onShare; icon = Icons.Outlined.Share; label = "share"
        }
        RepoTab.ISSUES -> {
            onClick = onCreateIssue; icon = Icons.Outlined.Add; label = "new issue"
        }
        RepoTab.RELEASES -> {
            onClick = { onDownloads("done") }; icon = Icons.Outlined.Download; label = "downloads"
        }
        RepoTab.WORKFLOWS -> {
            onClick = onDispatch; icon = Icons.Outlined.PlayArrow; label = "dispatch workflow"
        }
        else -> return
    }
    // Positioned by the parent Box alignment — a full-size wrapper would
    // swallow every touch on the content underneath.
    Box(
        modifier
            .padding(20.dp)
            .size(if (jewel) 56.dp else 52.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (jewel) pal.accent else pal.inverted)
            .clickable { onClick() },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (jewel) pal.inverted else pal.onInverted,
            modifier = Modifier.size(22.dp),
        )
    }
}

