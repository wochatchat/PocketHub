package com.pockethub.ui.profile

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.local.AccountEntity
import com.pockethub.data.remote.AccountRepository
import com.pockethub.data.remote.AuthInterceptor
import com.pockethub.data.remote.CachedRepository
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
    private val cache: CachedRepository,
    private val accounts: AccountRepository,
    private val authInterceptor: AuthInterceptor,
    private val publicApi: com.pockethub.data.remote.PublicEndpoints,
) : ViewModel() {

    /** Work-list scope — what to surface on the user's "to handle" board. */
    enum class WorkTab(val queryQualifier: String) {
        ASSIGNED("assignee"),
        MENTIONED("mentions"),
        CREATED("author"),
        INVOLVED("involves"),
    }

    private val _user = MutableStateFlow<com.pockethub.data.model.User?>(null)
    val user: StateFlow<com.pockethub.data.model.User?> = _user

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _starredTotal = MutableStateFlow(0)
    val starredTotal: StateFlow<Int> = _starredTotal

    val activeAccount: StateFlow<AccountEntity?> =
        accounts.activeAccount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // ── Work-list (Assigned / Mentioned / Created / Involved) ─────────────
    private val _workTab = MutableStateFlow(WorkTab.ASSIGNED)
    val workTab: StateFlow<WorkTab> = _workTab

    private val _workItems = MutableStateFlow<List<com.pockethub.data.model.Issue>>(emptyList())
    val workItems: StateFlow<List<com.pockethub.data.model.Issue>> = _workItems

    private val _isLoadingWork = MutableStateFlow(false)
    val isLoadingWork: StateFlow<Boolean> = _isLoadingWork

    private val _workError = MutableStateFlow<String?>(null)
    val workError: StateFlow<String?> = _workError

    private var loadedWorkLogin: String? = null
    private var loadedWorkTab: WorkTab? = null
    private var workRequestId = 0
    private var workJob: Job? = null
    private var profileJob: Job? = null
    private var profileRequestId = 0
    private var starredJob: Job? = null
    private var followListsJob: Job? = null
    private var followListsRequestId = 0
    private var followListsLoadedLogin: String? = null

    // ── Followers / following bottom sheet (same data source as UserDetail) ──
    private val _followers = MutableStateFlow<List<com.pockethub.data.model.User>>(emptyList())
    val followers: StateFlow<List<com.pockethub.data.model.User>> = _followers

    private val _followingList = MutableStateFlow<List<com.pockethub.data.model.User>>(emptyList())
    val followingList: StateFlow<List<com.pockethub.data.model.User>> = _followingList

    private val _isLoadingFollowLists = MutableStateFlow(false)
    val isLoadingFollowLists: StateFlow<Boolean> = _isLoadingFollowLists

    private val _followListsFailed = MutableStateFlow(false)
    val followListsFailed: StateFlow<Boolean> = _followListsFailed

    /** True when that failure was a permission/authorization class (403/404). */
    private val _followListsPermission = MutableStateFlow(false)
    val followListsPermission: StateFlow<Boolean> = _followListsPermission

    /** Load the signed-in user's followers + following (sheet data). */
    fun loadFollowLists(force: Boolean = false) {
        val login = _user.value?.login ?: return
        if (!force && followListsLoadedLogin == login) return
        if (followListsJob?.isActive == true) return
        val requestId = ++followListsRequestId
        followListsJob = viewModelScope.launch {
            _isLoadingFollowLists.value = true
            _followListsFailed.value = false
            try {
                coroutineScope {
                    // The two lists do not depend on each other; run both
                    // auth-first/fallback chains at the same time.
                    val followers = async {
                        com.pockethub.data.remote.withPublicFallback(
                            { api.getFollowers(login) },
                            { publicApi.getFollowers(login) },
                        )
                    }
                    val following = async {
                        com.pockethub.data.remote.withPublicFallback(
                            { api.getFollowing(login) },
                            { publicApi.getFollowing(login) },
                        )
                    }
                    val (f1, e1) = followers.await()
                    val (f2, e2) = following.await()
                    if (requestId != followListsRequestId || _user.value?.login != login) return@coroutineScope
                    _followers.value = f1 ?: emptyList()
                    _followingList.value = f2 ?: emptyList()
                    val firstError = e1 ?: e2
                    firstError?.let { issueReporter.reportError("Profile", "loadFollowLists", it) }
                    _followListsFailed.value = firstError != null
                    _followListsPermission.value = firstError is retrofit2.HttpException &&
                        (firstError as retrofit2.HttpException).code() in intArrayOf(403, 404)
                    followListsLoadedLogin = login.takeIf { firstError == null }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (requestId == followListsRequestId) _isLoadingFollowLists.value = false
            }
        }
    }

    init { loadProfile() }

    fun loadProfile(force: Boolean = false) {
        profileJob?.cancel()
        starredJob?.cancel()
        val requestId = ++profileRequestId
        val previousLogin = _user.value?.login
        if (force) {
            workJob?.cancel()
            workRequestId++
            _isLoadingWork.value = false
            followListsJob?.cancel()
            followListsRequestId++
            followListsLoadedLogin = null
            _isLoadingFollowLists.value = false
            _followers.value = emptyList()
            _followingList.value = emptyList()
            _followListsFailed.value = false
            _followListsPermission.value = false
        }
        profileJob = viewModelScope.launch {
            _isLoading.value = true
            try {
                val token = accounts.getActiveToken()
                if (requestId != profileRequestId) return@launch
                if (token.isNotBlank()) authInterceptor.token = token
                val me = api.getAuthenticatedUser()
                if (requestId != profileRequestId) return@launch

                if (previousLogin != null && !previousLogin.equals(me.login, ignoreCase = true)) {
                    workJob?.cancel()
                    workRequestId++
                    loadedWorkLogin = null
                    loadedWorkTab = null
                    _workItems.value = emptyList()
                    followListsJob?.cancel()
                    followListsRequestId++
                    followListsLoadedLogin = null
                    _isLoadingFollowLists.value = false
                    _followListsFailed.value = false
                    _followListsPermission.value = false
                    _followers.value = emptyList()
                    _followingList.value = emptyList()
                }
                _user.value = me

                // Star count is independent from the profile and work list. Keep
                // it in its own cancellable job so a slow GraphQL/REST fallback
                // does not hold the main profile spinner open.
                starredJob?.cancel()
                starredJob = viewModelScope.launch {
                    try {
                        val total = cache.getStarredTotalCount()
                        if (requestId == profileRequestId &&
                            _user.value?.login?.equals(me.login, ignoreCase = true) == true
                        ) {
                            _starredTotal.value = total
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // The profile remains usable when the optional count fails.
                    }
                }
                loadWorkList(_workTab.value, force = force)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != profileRequestId) return@launch
                issueReporter.reportError("Profile", "loadProfile", e)
            } finally {
                if (requestId == profileRequestId) _isLoading.value = false
            }
        }
    }

    fun switchWorkTab(tab: WorkTab) {
        if (_workTab.value == tab && _workItems.value.isNotEmpty()) return
        _workTab.value = tab
        loadWorkList(tab, force = false)
    }

    /** Fetch the user's work-list for the given qualifier. Cached by tab+login. */
    fun loadWorkList(tab: WorkTab, force: Boolean = false) {
        val login = _user.value?.login
        if (login.isNullOrBlank()) return
        if (!force && loadedWorkLogin == login && loadedWorkTab == tab && _workError.value == null) return
        loadedWorkLogin = login
        loadedWorkTab = tab
        workJob?.cancel()
        val requestId = ++workRequestId
        workJob = viewModelScope.launch {
            _isLoadingWork.value = true
            _workError.value = null
            try {
                // state:open keeps the board actionable; sort by updated desc so the
                // freshest items surface first. GitHub /search/issues returns issues
                // and PRs together — `pullRequest` on each item distinguishes them.
                val q = "${tab.queryQualifier}:$login state:open"
                val result = api.searchIssues(q, sort = "updated", order = "desc", perPage = 30)
                if (requestId != workRequestId || _user.value?.login != login) return@launch
                _workItems.value = result.items
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != workRequestId || _user.value?.login != login) return@launch
                issueReporter.reportError("Profile", "loadWorkList", e)
                _workError.value = e.userMessage("Failed to load work list")
                _workItems.value = emptyList()
            } finally {
                if (requestId == workRequestId) _isLoadingWork.value = false
            }
        }
    }

    fun refreshWorkList() = loadWorkList(_workTab.value, force = true)

    fun refresh() {
        _followListsFailed.value = false
        loadProfile(force = true)
    }

}
