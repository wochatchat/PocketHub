package com.pockethub.ui.search

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.model.Issue
import com.pockethub.data.model.Repository
import com.pockethub.data.model.User
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchTab { REPOS, USERS, CODE, ISSUES }

enum class SortOrder(val apiValue: String) {
    DESC("desc"),
    ASC("asc"),
}

/** Repo search sort options; "" = GitHub default ("best match"). */
enum class RepoSort(val apiValue: String?) {
    BEST_MATCH(null),
    STARS("stars"),
    FORKS("forks"),
    UPDATED("updated"),
}

/** User search sort options; "" = GitHub default ("best match"). */
enum class UserSort(val apiValue: String?) {
    BEST_MATCH(null),
    FOLLOWERS("followers"),
    REPOSITORIES("repositories"),
    JOINED("joined"),
}

/** Issue search sort options (works on /search/issues). */
enum class IssueSort(val apiValue: String) {
    CREATED("created"),
    UPDATED("updated"),
    COMMENTS("comments"),
}

/** Issue / PR type filter for the Issues tab. */
enum class IssueType(val qualifier: String) {
    ALL(""),
    ISSUE(" is:issue"),
    PR(" is:pr"),
}

/** Issue state filter for the Issues tab. */
enum class IssueState(val qualifier: String) {
    ALL(""),
    OPEN(" state:open"),
    CLOSED(" state:closed"),
}

/**
 * Curated list of common programming languages shown as one-tap chips in the
 * repos filter row. The user can still pick "Other…" and type a custom name
 * for anything not listed here.
 */
val COMMON_LANGUAGES: List<String> = listOf(
    "Kotlin", "Java", "Python", "JavaScript", "TypeScript", "Go", "Rust",
    "C", "C++", "C#", "Swift", "Ruby", "PHP", "Dart", "Scala", "Shell",
    "HTML", "CSS", "Vue", "Lua", "Elixir", "Haskell", "OCaml",
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
    private val historyRepository: com.pockethub.data.remote.HistoryRepository,
) : ViewModel() {

    var query = MutableStateFlow("")
    var currentTab = MutableStateFlow(SearchTab.REPOS)

    /** Persisted search history, most-recent first. Shown when no search has run yet. */
    val searchHistory: kotlinx.coroutines.flow.StateFlow<List<String>> =
        historyRepository.searchHistory.stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Repos tab sort + order — applied as `sort` & `order` query params. */
    var repoSort = MutableStateFlow(RepoSort.BEST_MATCH)
    var sortOrder = MutableStateFlow(SortOrder.DESC)
    /** Optional language filter — appended as `language:` qualifier in the q string. Empty = any. */
    var repoLanguage = MutableStateFlow("")

    /** Users tab sort — applied as `sort` query param. */
    var userSort = MutableStateFlow(UserSort.BEST_MATCH)
    /** Users tab order — shared with repos tab. */
    var userOrder = MutableStateFlow(SortOrder.DESC)

    /** Code tab language filter — appended as `language:` qualifier. Empty = any. */
    var codeLanguage = MutableStateFlow("")
    /** Code tab extension filter — appended as `extension:xxx` qualifier. Empty = any. */
    var codeExtension = MutableStateFlow("")

    /** Issues tab filters — all qualifiers appended to q string. */
    var issueSort = MutableStateFlow(IssueSort.UPDATED)
    /** Issues tab order — shared with repos tab. */
    var issueOrder = MutableStateFlow(SortOrder.DESC)
    var issueType = MutableStateFlow(IssueType.ALL)
    var issueState = MutableStateFlow(IssueState.ALL)

    private val _repos = MutableStateFlow<List<Repository>>(emptyList())
    val repos: StateFlow<List<Repository>> = _repos

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users

    private val _code = MutableStateFlow<List<GitHubApi.CodeSearchItem>>(emptyList())
    val code: StateFlow<List<GitHubApi.CodeSearchItem>> = _code

    private val _issues = MutableStateFlow<List<Issue>>(emptyList())
    val issues: StateFlow<List<Issue>> = _issues

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** The query that produced the currently displayed results ("" = nothing searched yet). */
    private val _searchedQuery = MutableStateFlow("")
    val searchedQuery: StateFlow<String> = _searchedQuery.asStateFlow()

    // Pagination state is tracked per tab so switching back and forth doesn't lose the page.
    private val pages = mutableMapOf<SearchTab, Int>()
    private val totalCounts = mutableMapOf<SearchTab, Int>()
    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var searchRequestId = 0

    fun search() {
        val q = query.value.trim()
        if (q.isBlank()) return
        viewModelScope.launch { historyRepository.recordSearch(q) }
        val tab = currentTab.value
        val repoSortSnapshot = repoSort.value
        val repoOrderSnapshot = sortOrder.value
        val repoLanguageSnapshot = repoLanguage.value
        val userSortSnapshot = userSort.value
        val userOrderSnapshot = userOrder.value
        val codeLanguageSnapshot = codeLanguage.value
        val codeExtensionSnapshot = codeExtension.value
        val issueSortSnapshot = issueSort.value
        val issueOrderSnapshot = issueOrder.value
        val issueTypeSnapshot = issueType.value
        val issueStateSnapshot = issueState.value
        searchJob?.cancel()
        loadMoreJob?.cancel()
        searchJob = null
        loadMoreJob = null
        val requestId = ++searchRequestId
        _isLoadingMore.value = false
        searchJob = viewModelScope.launch {
            _isLoading.update { true }
            _error.update { null }
            try {
                when (tab) {
                    SearchTab.REPOS -> {
                        val r = api.searchRepositories(
                            query = composeRepoQuery(q, repoLanguageSnapshot),
                            page = 1,
                            sort = repoSortSnapshot.apiValue,
                            order = if (repoSortSnapshot.apiValue == null) null else repoOrderSnapshot.apiValue,
                        )
                        if (requestId != searchRequestId) return@launch
                        _repos.update { r.items }
                        totalCounts[tab] = r.total_count
                    }
                    SearchTab.USERS -> {
                        val r = api.searchUsers(
                            query = q,
                            page = 1,
                            sort = userSortSnapshot.apiValue,
                            order = if (userSortSnapshot.apiValue == null) null else userOrderSnapshot.apiValue,
                        )
                        if (requestId != searchRequestId) return@launch
                        _users.update { r.items }
                        totalCounts[tab] = r.total_count
                    }
                    SearchTab.CODE -> {
                        val r = api.searchCode(
                            composeCodeQuery(q, codeLanguageSnapshot, codeExtensionSnapshot),
                            page = 1,
                        )
                        if (requestId != searchRequestId) return@launch
                        _code.update { r.items }
                        totalCounts[tab] = r.total_count
                    }
                    SearchTab.ISSUES -> {
                        val r = api.searchIssues(
                            query = composeIssueQuery(q, issueTypeSnapshot, issueStateSnapshot),
                            page = 1,
                            sort = issueSortSnapshot.apiValue,
                            order = issueOrderSnapshot.apiValue,
                        )
                        if (requestId != searchRequestId) return@launch
                        _issues.update { r.items }
                        totalCounts[tab] = r.total_count
                    }
                }
                if (requestId != searchRequestId) return@launch
                pages[tab] = 1
                _searchedQuery.update { q }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != searchRequestId) return@launch
                issueReporter.reportError("Search", "search", e)
                _error.update { e.userMessage("Search failed") }
                // Keep previous results visible — the error state only shows when there's
                // nothing to display.
            } finally {
                if (requestId == searchRequestId) _isLoading.update { false }
            }
        }
    }

    fun loadMore() {
        val q = _searchedQuery.value
        if (q.isBlank() || _isLoading.value || _error.value != null) return
        if (loadMoreJob?.isActive == true) return

        val tab = currentTab.value
        val nextPage = (pages[tab] ?: 1) + 1
        val requestId = searchRequestId
        // Snapshot every filter used by the request. A filter change starts a
        // new search and invalidates this page instead of letting it append data
        // from the new query into the old result list.
        val repoSortSnapshot = repoSort.value
        val repoOrderSnapshot = sortOrder.value
        val repoLanguageSnapshot = repoLanguage.value
        val userSortSnapshot = userSort.value
        val userOrderSnapshot = userOrder.value
        val codeLanguageSnapshot = codeLanguage.value
        val codeExtensionSnapshot = codeExtension.value
        val issueSortSnapshot = issueSort.value
        val issueOrderSnapshot = issueOrder.value
        val issueTypeSnapshot = issueType.value
        val issueStateSnapshot = issueState.value

        val job = viewModelScope.launch {
            _isLoadingMore.value = true
            try {
                if (requestId != searchRequestId || currentTab.value != tab) return@launch
                when (tab) {
                    SearchTab.REPOS -> {
                        if (_repos.value.size >= (totalCounts[tab] ?: Int.MAX_VALUE)) return@launch
                        val r = api.searchRepositories(
                            query = composeRepoQuery(q, repoLanguageSnapshot),
                            page = nextPage,
                            sort = repoSortSnapshot.apiValue,
                            order = if (repoSortSnapshot.apiValue == null) null else repoOrderSnapshot.apiValue,
                        )
                        if (requestId != searchRequestId || currentTab.value != tab) return@launch
                        if (r.items.isEmpty()) { totalCounts[tab] = _repos.value.size; return@launch }
                        _repos.update { it + r.items }
                        totalCounts[tab] = r.total_count
                    }
                    SearchTab.USERS -> {
                        if (_users.value.size >= (totalCounts[tab] ?: Int.MAX_VALUE)) return@launch
                        val r = api.searchUsers(
                            query = q,
                            page = nextPage,
                            sort = userSortSnapshot.apiValue,
                            order = if (userSortSnapshot.apiValue == null) null else userOrderSnapshot.apiValue,
                        )
                        if (requestId != searchRequestId || currentTab.value != tab) return@launch
                        if (r.items.isEmpty()) { totalCounts[tab] = _users.value.size; return@launch }
                        _users.update { it + r.items }
                        totalCounts[tab] = r.total_count
                    }
                    SearchTab.CODE -> {
                        if (_code.value.size >= (totalCounts[tab] ?: Int.MAX_VALUE)) return@launch
                        val r = api.searchCode(
                            composeCodeQuery(q, codeLanguageSnapshot, codeExtensionSnapshot),
                            page = nextPage,
                        )
                        if (requestId != searchRequestId || currentTab.value != tab) return@launch
                        if (r.items.isEmpty()) { totalCounts[tab] = _code.value.size; return@launch }
                        _code.update { it + r.items }
                        totalCounts[tab] = r.total_count
                    }
                    SearchTab.ISSUES -> {
                        if (_issues.value.size >= (totalCounts[tab] ?: Int.MAX_VALUE)) return@launch
                        val r = api.searchIssues(
                            query = composeIssueQuery(q, issueTypeSnapshot, issueStateSnapshot),
                            page = nextPage,
                            sort = issueSortSnapshot.apiValue,
                            order = issueOrderSnapshot.apiValue,
                        )
                        if (requestId != searchRequestId || currentTab.value != tab) return@launch
                        if (r.items.isEmpty()) { totalCounts[tab] = _issues.value.size; return@launch }
                        _issues.update { it + r.items }
                        totalCounts[tab] = r.total_count
                    }
                }
                pages[tab] = nextPage
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != searchRequestId || currentTab.value != tab) return@launch
                issueReporter.reportError("Search", "loadMore", e)
                // Keep the previous page counter so a later scroll retries the
                // same page instead of silently skipping it.
            } finally {
                if (requestId == searchRequestId) _isLoadingMore.value = false
            }
        }
        loadMoreJob = job
    }

    fun canLoadMore(tab: SearchTab): Boolean {
        if (_searchedQuery.value.isBlank()) return false
        val size = when (tab) {
            SearchTab.REPOS -> _repos.value.size
            SearchTab.USERS -> _users.value.size
            SearchTab.CODE -> _code.value.size
            SearchTab.ISSUES -> _issues.value.size
        }
        return size > 0 && size < (totalCounts[tab] ?: Int.MAX_VALUE)
    }

    fun switchTab(tab: SearchTab) {
        if (currentTab.value == tab) return
        loadMoreJob?.cancel()
        loadMoreJob = null
        searchJob?.cancel()
        searchJob = null
        searchRequestId++
        _isLoading.value = false
        _isLoadingMore.value = false
        currentTab.value = tab
        // Only hit the network if this tab has no results for the current query yet;
        // otherwise keep the previously fetched results (and their error state).
        val hasResults = when (tab) {
            SearchTab.REPOS -> _repos.value.isNotEmpty()
            SearchTab.USERS -> _users.value.isNotEmpty()
            SearchTab.CODE -> _code.value.isNotEmpty()
            SearchTab.ISSUES -> _issues.value.isNotEmpty()
        }
        if (!hasResults) _error.update { null }
        if (query.value.isNotBlank() && !hasResults) search()
    }

    /** Apply a new sort/order/language to the repos tab and re-search immediately. */
    fun applyRepoFilters(
        sort: RepoSort = repoSort.value,
        order: SortOrder = sortOrder.value,
        language: String = repoLanguage.value,
    ) {
        repoSort.value = sort
        sortOrder.value = order
        repoLanguage.value = language
        if (query.value.isNotBlank()) search()
    }

    /** Compose the GitHub search query string — user text plus optional `language:` qualifier. */
    private fun composeRepoQuery(rawQuery: String, language: String): String {
        val trimmed = rawQuery.trim()
        if (language.isBlank()) return trimmed
        // GitHub supports `language:Kotlin` as a qualifier in q. Words and quoted
        // strings are left intact; just append the qualifier.
        return "$trimmed language:$language"
    }

    /** Apply users tab filters and re-search. */
    fun applyUsersFilters(
        sort: UserSort = userSort.value,
        order: SortOrder = userOrder.value,
    ) {
        userSort.value = sort
        userOrder.value = order
        if (query.value.isNotBlank()) search()
    }

    /**
     * Apply code tab filters and re-search. Language and extension are appended
     * to the q string (language: / extension: qualifiers).
     */
    fun applyCodeFilters(
        language: String = codeLanguage.value,
        extension: String = codeExtension.value,
    ) {
        codeLanguage.value = language
        codeExtension.value = extension
        if (query.value.isNotBlank()) search()
    }

    /** Compose code search query — append `language:` and `extension:` qualifiers. */
    private fun composeCodeQuery(rawQuery: String, language: String, extension: String): String {
        val trimmed = rawQuery.trim()
        val langPart = if (language.isBlank()) "" else " language:$language"
        val extPart = if (extension.isBlank()) "" else " extension:$extension"
        val composed = langPart + extPart
        return if (composed.isBlank()) trimmed else "$trimmed$composed"
    }

    /** Apply issues tab filters and re-search. */
    fun applyIssuesFilters(
        sort: IssueSort = issueSort.value,
        order: SortOrder = issueOrder.value,
        type: IssueType = issueType.value,
        state: IssueState = issueState.value,
    ) {
        issueSort.value = sort
        issueOrder.value = order
        issueType.value = type
        issueState.value = state
        if (query.value.isNotBlank()) search()
    }

    /** Compose issue search query — append `is:issue`/`is:pr` and `state:` qualifiers. */
    private fun composeIssueQuery(rawQuery: String, type: IssueType, state: IssueState): String {
        val trimmed = rawQuery.trim()
        val composed = type.qualifier + state.qualifier
        return if (composed.isBlank()) trimmed else "$trimmed$composed"
    }

    // ── Search history ─────────────────────────────────────────────

    fun removeSearchHistory(query: String) {
        viewModelScope.launch { historyRepository.removeSearch(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { historyRepository.clearSearchHistory() }
    }

    /** Re-run a past query from the history list. */
    fun submitSearch(query: String) {
        query.value = query
        search()
    }
}
