package com.pockethub.ui.repo


import androidx.lifecycle.viewModelScope
import com.pockethub.data.model.Issue
import com.pockethub.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PR_PAGE_SIZE = 30
private const val COMMENT_COUNT_PAGE_SIZE = 100
private const val MAX_COMMENT_COUNT_PAGES = 5

private data class CommentCountPage(
    val items: List<Issue>,
    val reachesEnd: Boolean,
)

private suspend fun RepoDetailViewModel.fetchCommentCountPage(
    owner: String,
    repo: String,
    state: String,
    page: Int,
): CommentCountPage? {
    return try {
        val items = api.getIssues(
            owner,
            repo,
            state = state,
            page = page,
            perPage = COMMENT_COUNT_PAGE_SIZE,
        )
        CommentCountPage(items = items, reachesEnd = items.size < COMMENT_COUNT_PAGE_SIZE)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        issueReporter.reportError("RepoDetail", "hydratePullCommentCounts", e)
        null
    }
}

private fun RepoDetailViewModel.recordCommentCountPage(page: Int, result: CommentCountPage) {
    loadedCommentCountPages += page
    result.items
        .asSequence()
        .filter { it.pullRequest != null }
        .forEach { pullCommentCounts[it.number] = it.comments }
    if (result.reachesEnd) commentCountReachedEnd = true
}

private suspend fun RepoDetailViewModel.hydratePullCommentCounts(
    owner: String,
    repo: String,
    state: String,
    needed: Set<Int>,
    firstPageAttempted: Boolean,
    firstPage: CommentCountPage?,
    requestId: Int,
): Map<Int, Int>? {
    if (requestId != pullsRequestId) return null
    if (firstPage != null) recordCommentCountPage(page = 1, result = firstPage)

    // Page 1 is normally enough. If a repo has many issues ahead of its PRs,
    // continue through a small bounded window. Pages already read for an earlier
    // PR page stay in memory, so scrolling no longer repeats the same scan.
    val page = when {
        firstPageAttempted -> 2
        1 !in loadedCommentCountPages -> 1
        else -> (loadedCommentCountPages.maxOrNull() ?: 0) + 1
    }
    var nextPage = page
    while (
        needed.any { it !in pullCommentCounts } &&
        !commentCountReachedEnd &&
        nextPage <= MAX_COMMENT_COUNT_PAGES
    ) {
        if (requestId != pullsRequestId) return null
        if (nextPage in loadedCommentCountPages) {
            nextPage++
            continue
        }
        val result = fetchCommentCountPage(owner, repo, state, nextPage) ?: break
        if (requestId != pullsRequestId) return null
        recordCommentCountPage(nextPage, result)
        nextPage++
    }
    return pullCommentCounts
}

internal fun RepoDetailViewModel.loadIssues(owner: String, repo: String, state: String? = null, force: Boolean = false): Job? {
    val effectiveState = state ?: _issueStateFilter.value.apiValue
    val loadKey = "$owner/$repo:$effectiveState|${_issueSearchQuery.value}"
    if (!force && loadedIssueState == loadKey) {
        if (issueLoadJob?.isActive == true) return issueLoadJob
        if (issuePage > 0) return null
    }

    val keyChanged = loadedIssueState != loadKey
    loadedIssueState = loadKey
    issueLoadJob?.cancel()
    _isLoadingIssues.value = false
    _isLoadingMoreIssues.value = false
    issuePage = 0
    issuesCanLoadMore = true
    if (keyChanged) _issues.value = emptyList()

    val requestId = ++issueRequestId
    val job = fetchIssuesPage(
        owner = owner,
        repo = repo,
        state = effectiveState,
        page = 1,
        requestId = requestId,
        append = false,
        forceFresh = force,
        searchQuery = _issueSearchQuery.value,
    )
    issueLoadJob = job
    return job
}

internal fun RepoDetailViewModel.loadPulls(owner: String, repo: String, force: Boolean = false): Job? {
    // Dedicated /pulls endpoint with the PR tab's OWN filter. The old code
    // seeded _pulls from the /issues endpoint (page 1 mixes issues and PRs,
    // so 30 items could contain just 1 PR) and the guard then treated that
    // stale data as "already loaded" — the "only one PR shows / All is empty" bug.
    val effectiveState = _prStateFilter.value
    val loadKey = "$owner/$repo:${effectiveState.apiValue}"
    if (!force && loadedPullState == loadKey) {
        if (pullsLoadJob?.isActive == true) return pullsLoadJob
        if (prPage > 0) return null
    }

    val keyChanged = loadedPullState != loadKey
    loadedPullState = loadKey
    pullsLoadJob?.cancel()
    _isLoadingPulls.value = false
    _isLoadingMorePulls.value = false
    prPage = 0
    pullsCanLoadMore = true
    if (keyChanged) _pulls.value = emptyList()

    val issuesState = if (effectiveState == PRStateFilter.MERGED) "closed" else effectiveState.apiValue
    val commentKey = "$owner/$repo:$issuesState"
    if (force || commentCountCacheKey != commentKey) {
        pullCommentCounts.clear()
        loadedCommentCountPages.clear()
        commentCountReachedEnd = false
    }
    commentCountCacheKey = commentKey

    val requestId = ++pullsRequestId
    val job = fetchPullsPage(
        owner = owner,
        repo = repo,
        filter = effectiveState,
        page = 1,
        requestId = requestId,
        append = false,
    )
    pullsLoadJob = job
    return job
}

/** Fetch the next page of PRs for the current filter. */
internal fun RepoDetailViewModel.loadMorePulls(owner: String, repo: String) {
    if (!pullsCanLoadMore || pullsLoadJob?.isActive == true) return
    val page = prPage + 1
    val job = fetchPullsPage(
        owner = owner,
        repo = repo,
        filter = _prStateFilter.value,
        page = page,
        requestId = pullsRequestId,
        append = true,
    )
    pullsLoadJob = job
}

/** Fetch the next page of issues for the current filter. */
internal fun RepoDetailViewModel.loadMoreIssues(owner: String, repo: String) {
    if (!issuesCanLoadMore || issueLoadJob?.isActive == true) return
    val page = issuePage + 1
    val job = fetchIssuesPage(
        owner = owner,
        repo = repo,
        state = _issueStateFilter.value.apiValue,
        page = page,
        requestId = issueRequestId,
        append = true,
        searchQuery = _issueSearchQuery.value,
    )
    issueLoadJob = job
}

internal fun RepoDetailViewModel.fetchPullsPage(
    owner: String,
    repo: String,
    filter: PRStateFilter,
    page: Int,
    requestId: Int,
    append: Boolean,
): Job {
    return viewModelScope.launch {
        if (requestId != pullsRequestId) return@launch
        if (append) _isLoadingMorePulls.update { true } else _isLoadingPulls.update { true }
        try {
            // MERGED: the /pulls list endpoint has no merged param — fetch
            // closed and filter on merged_at client-side.
            val apiState = if (filter == PRStateFilter.MERGED) "closed" else filter.apiValue
            val issuesState = if (filter == PRStateFilter.MERGED) "closed" else apiState

            // The /pulls list omits comment counts. Start the first comment
            // page alongside the PR request when it has not already been read.
            // Later pages are fetched only when this PR page needs them.
            val firstCommentPage = if (
                1 !in loadedCommentCountPages && !commentCountReachedEnd
            ) {
                async { fetchCommentCountPage(owner, repo, issuesState, page = 1) }
            } else {
                null
            }

            val rawPulls = api.getPullRequests(
                owner,
                repo,
                state = apiState,
                page = page,
                perPage = PR_PAGE_SIZE,
            )
            if (requestId != pullsRequestId) return@launch

            pullsCanLoadMore = rawPulls.size >= PR_PAGE_SIZE
            var pulls = if (filter == PRStateFilter.MERGED) {
                rawPulls.filter { it.isMerged }
            } else {
                rawPulls
            }

            // Publish each page only after best-effort count hydration so rows
            // do not first show zero and then visibly change. The count pages
            // are retained in the ViewModel and reused by later PR pages.
            if (pulls.isNotEmpty()) {
                val needed = pulls.mapTo(mutableSetOf()) { it.number }
                val counts = hydratePullCommentCounts(
                    owner = owner,
                    repo = repo,
                    state = issuesState,
                    needed = needed,
                    firstPageAttempted = firstCommentPage != null,
                    firstPage = firstCommentPage?.await(),
                    requestId = requestId,
                )
                if (requestId != pullsRequestId) return@launch
                if (counts != null) {
                    pulls = pulls.map { pr ->
                        counts[pr.number]?.let { count ->
                            if (count != pr.comments) pr.copy(comments = count) else pr
                        } ?: pr
                    }
                }
            } else {
                firstCommentPage?.cancel()
            }

            if (requestId != pullsRequestId) return@launch
            if (append) {
                val existingIds = _pulls.value.mapTo(mutableSetOf()) { it.id }
                _pulls.update { current -> current + pulls.filter { it.id !in existingIds } }
            } else {
                _pulls.value = pulls
            }
            prPage = page
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (requestId != pullsRequestId) return@launch
            issueReporter.reportError("RepoDetail", "fetchPullsPage", e)
            if (!append) _pulls.value = emptyList()
            _error.update { e.userMessage("Failed to load pull requests") }
        } finally {
            if (requestId == pullsRequestId) {
                if (append) _isLoadingMorePulls.update { false } else _isLoadingPulls.update { false }
            }
        }
    }
}

internal fun RepoDetailViewModel.fetchIssuesPage(
    owner: String,
    repo: String,
    state: String,
    page: Int,
    requestId: Int,
    append: Boolean,
    forceFresh: Boolean = false,
    searchQuery: String = "",
): Job {
    return viewModelScope.launch {
        if (requestId != issueRequestId) return@launch
        if (append) _isLoadingMoreIssues.update { true } else _isLoadingIssues.update { true }
        try {
            // A non-blank keyword switches this tab from the browse list to a
            // repo-scoped search. Server-side because client-side filtering
            // would only see the 30 rows loaded so far.
            val all = if (searchQuery.isNotBlank()) {
                api.searchIssues(
                    query = buildIssueSearchQuery(owner, repo, state, searchQuery),
                    sort = "updated",
                    order = "desc",
                    page = page,
                    perPage = PR_PAGE_SIZE,
                ).items
            } else {
                // forceFresh goes straight to the network (bypassing the 5-min TTL)
                // so pull-to-refresh always re-fetches instead of serving the same
                // cached blob — the "spinner spins but nothing changes" bug.
                cache.getIssues(owner, repo, state = state, page = page, forceFresh = forceFresh)
            }
            if (requestId != issueRequestId) return@launch

            // PRs used to be seeded here from the /issues response — that
            // clobbered the PR tab's list (page 1 of /issues holds at most a
            // couple PRs among 30 items). The PR tab is fed exclusively by
            // fetchPullsPage now.
            val issuesOnly = all.filter { it.pullRequest == null }
            if (append) {
                val existingIssueIds = _issues.value.mapTo(mutableSetOf()) { it.id }
                _issues.update { current -> current + issuesOnly.filter { it.id !in existingIssueIds } }
            } else {
                _issues.value = issuesOnly
            }
            issuePage = page
            issuesCanLoadMore = all.size >= PR_PAGE_SIZE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (requestId != issueRequestId) return@launch
            issueReporter.reportError("RepoDetail", "fetchIssuesPage", e)
            if (!append) _issues.value = emptyList()
            _error.update { e.userMessage("Failed to load issues") }
        } finally {
            if (requestId == issueRequestId) {
                if (append) _isLoadingMoreIssues.update { false } else _isLoadingIssues.update { false }
            }
        }
    }
}

/**
 * Build the /search/issues q string for the Issues-tab keyword filter.
 * Scope is pinned to the repo and the active state chip; GitHub's default
 * "best match" ordering is replaced by updated-desc in the caller.
 */
internal fun buildIssueSearchQuery(owner: String, repo: String, state: String, keyword: String): String {
    val stateQualifier = when (state) {
        "open" -> " state:open"
        "closed" -> " state:closed"
        else -> ""
    }
    return "repo:$owner/$repo$stateQualifier $keyword"
}
