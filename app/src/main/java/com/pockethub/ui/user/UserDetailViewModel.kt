package com.pockethub.ui.user

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.model.FeedEvent
import com.pockethub.data.model.Repository
import com.pockethub.data.model.User
import com.pockethub.data.remote.CachedRepository
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UserDetailViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
    private val cache: CachedRepository,
    private val publicApi: com.pockethub.data.remote.PublicEndpoints,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val session: com.pockethub.data.remote.SessionState,
) : ViewModel() {

    /** Guest mode: no follow button, no GET /user probe. */
    val isGuest: StateFlow<Boolean> = session.isGuest.stateIn(
        viewModelScope, SharingStarted.Eagerly, false,
    )

    private val _user = MutableStateFlow<User?>(null)
    val user: StateFlow<User?> = _user

    private val _repos = MutableStateFlow<List<Repository>>(emptyList())
    val repos: StateFlow<List<Repository>> = _repos

    private val _events = MutableStateFlow<List<FeedEvent>>(emptyList())
    val events: StateFlow<List<FeedEvent>> = _events

    private val _isLoadingEvents = MutableStateFlow(false)
    val isLoadingEvents: StateFlow<Boolean> = _isLoadingEvents.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _isFollowing = MutableStateFlow(false)
    val isFollowing: StateFlow<Boolean> = _isFollowing

    private val _followActionInProgress = MutableStateFlow(false)
    val followActionInProgress: StateFlow<Boolean> = _followActionInProgress

    private var loadedLogin: String? = null
    private var loadJob: Job? = null
    private var loadRequestId = 0
    private var followActionJob: Job? = null
    private var followActionRequestId = 0

    /** Activity is fetched only when the user opens the Activity segment. */
    private var eventsJob: Job? = null
    private var eventsRequestId = 0
    private var eventsLoadedLogin: String? = null
    private var eventsRequested = false

    /** Both follow lists are fetched together and reused while viewing this user. */
    private var followListsJob: Job? = null
    private var followListsRequestId = 0
    private var followListsLoadedLogin: String? = null

    private val _followers = MutableStateFlow<List<User>>(emptyList())
    val followers: StateFlow<List<User>> = _followers

    private val _followingList = MutableStateFlow<List<User>>(emptyList())
    val followingList: StateFlow<List<User>> = _followingList

    private val _isLoadingFollowLists = MutableStateFlow(false)
    val isLoadingFollowLists: StateFlow<Boolean> = _isLoadingFollowLists

    /** True when viewing your own profile — hides the follow button. */
    private val _isSelf = MutableStateFlow(false)
    val isSelf: StateFlow<Boolean> = _isSelf

    /** Whether the profile is an Organization — orgs can't be followed on GitHub. */
    private val _isOrganization = MutableStateFlow(false)
    val isOrganization: StateFlow<Boolean> = _isOrganization

    /** One-shot message for follow / follow-list failures (shown as a toast). */
    private val _followMessage = MutableStateFlow<String?>(null)
    val followMessage: StateFlow<String?> = _followMessage

    /** True when the last follow-lists load failed — the sheet shows retry. */
    private val _followListsFailed = MutableStateFlow(false)
    val followListsFailed: StateFlow<Boolean> = _followListsFailed

    /** Human-readable reason for the last follow-lists load failure. */
    private val _followListsError = MutableStateFlow<String?>(null)
    val followListsError: StateFlow<String?> = _followListsError

    /** True when that failure was a permission/authorization class (403/404). */
    private val _followListsPermission = MutableStateFlow(false)
    val followListsPermission: StateFlow<Boolean> = _followListsPermission

    fun consumeFollowMessage() {
        _followMessage.update { null }
    }

    fun loadUser(login: String, force: Boolean = false) {
        if (!force && loadedLogin == login && (_user.value != null || loadJob?.isActive == true)) return
        val loginChanged = loadedLogin != login
        val reloadEvents = force && eventsRequested
        loadedLogin = login
        if (loginChanged || force) {
            _user.value = null
            _repos.value = emptyList()
            _events.value = emptyList()
        }
        // Invalidate every secondary response before starting the new profile.
        // This matters when navigation changes from /user/a to /user/b while a
        // slow repository or relation request for a is still in flight.
        loadJob?.cancel()
        followActionJob?.cancel()
        followActionRequestId++
        _followActionInProgress.value = false
        eventsJob?.cancel()
        eventsRequestId++
        eventsLoadedLogin = null
        eventsRequested = false
        _isLoadingEvents.value = false
        followListsJob?.cancel()
        followListsRequestId++
        followListsLoadedLogin = null
        _isLoadingFollowLists.value = false
        _followers.value = emptyList()
        _followingList.value = emptyList()
        _followListsFailed.value = false
        _followListsError.value = null
        _followListsPermission.value = false
        _isFollowing.value = false
        _isSelf.value = false
        val requestId = ++loadRequestId
        loadJob = viewModelScope.launch {
            _isLoading.update { true }
            _error.update { null }
            try {
                if (force) {
                    cache.invalidateUserRepositories(login)
                    _repos.value = emptyList()
                    _events.value = emptyList()
                }
                val profile = api.getUser(login)
                if (requestId != loadRequestId) return@launch
                _user.value = profile
                // Orgs can't be followed (GitHub web shows no follow button on
                // org pages either) — gate the follow button on account type.
                _isOrganization.value = profile.type.equals("Organization", ignoreCase = true)
                if (reloadEvents) loadEventsIfNeeded(force = true)

                // These requests are independent. Launching them as children
                // keeps the fast user-switch cancellation behavior of the old
                // implementation while allowing the profile to render as soon
                // as the primary user payload is available.
                launch {
                    try {
                        val repositories = if (force) {
                            api.getUserRepositories(login, sort = "updated")
                        } else {
                            cache.getUserRepositories(login, sort = "updated")
                        }
                        if (requestId == loadRequestId) _repos.value = repositories
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Repository loading is non-fatal to the profile header.
                    }
                }
                launch {
                    // Guest mode: GET /user and the following check both need
                    // an account — skip them, the follow button stays hidden.
                    if (session.isGuestNow()) return@launch
                    try {
                        val me = api.getAuthenticatedUser()
                        val self = me.login.equals(login, ignoreCase = true)
                        val following = if (self) false else api.checkFollowing(login).isSuccessful
                        if (requestId == loadRequestId && loadedLogin == login) {
                            _isSelf.value = self
                            _isFollowing.value = following
                            if (self) _user.value = me
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Follow state is optional; keep the profile usable.
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != loadRequestId) return@launch
                issueReporter.reportError("UserDetail", "loadUser", e)
                _error.update { e.userMessage("Failed to load user") }
            } finally {
                if (requestId == loadRequestId) _isLoading.update { false }
            }
        }
    }

    /** Fetch public activity only when the Activity segment is first opened. */
    fun loadEventsIfNeeded(force: Boolean = false) {
        val login = loadedLogin ?: return
        if (!force && (eventsRequested || eventsLoadedLogin == login || eventsJob?.isActive == true)) return
        eventsJob?.cancel()
        val requestId = ++eventsRequestId
        eventsRequested = true
        eventsJob = viewModelScope.launch {
            _isLoadingEvents.value = true
            try {
                val result = api.getUserEvents(login)
                if (requestId == eventsRequestId && loadedLogin == login) {
                    _events.value = result
                    eventsLoadedLogin = login
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (requestId == eventsRequestId && loadedLogin == login) {
                    _events.value = emptyList()
                    // Let a later visit to the Activity segment retry a
                    // transient failure instead of treating it as loaded.
                    eventsLoadedLogin = null
                    eventsRequested = false
                }
            } finally {
                if (requestId == eventsRequestId) _isLoadingEvents.value = false
            }
        }
    }

    /** Toggle follow / unfollow on the loaded user. */
    fun toggleFollow() {
        val login = loadedLogin ?: return
        if (_followActionInProgress.value || _isSelf.value) return
        val requestId = ++followActionRequestId
        followActionJob?.cancel()
        followActionJob = viewModelScope.launch {
            _followActionInProgress.update { true }
            try {
                val currentlyFollowing = _isFollowing.value
                val resp = if (currentlyFollowing) api.unfollowUser(login) else api.followUser(login)
                if (resp.isSuccessful) {
                    if (requestId != followActionRequestId || loadedLogin != login) return@launch
                    _isFollowing.update { !currentlyFollowing }
                    // Optimistically adjust the follower count shown in the stats row.
                    _user.update { u ->
                        u?.copy(followers = (u.followers ?: 0) + if (currentlyFollowing) -1 else 1)
                    }
                } else if (resp.code() == 404) {
                    // Two distinct 404 causes with different remedies. The
                    // response's X-OAuth-Scopes header tells them apart:
                    // scope absent → token predates user:follow (re-login);
                    // scope present → org OAuth-app restriction (browser).
                    val hasFollowScope = resp.headers()["x-oauth-scopes"]
                        ?.split(',')?.map { it.trim() }
                        ?.any { it == "user" || it == "user:follow" }
                    val msg = when (hasFollowScope) {
                        false -> appContext.getString(com.pockethub.R.string.follow_needs_relogin)
                        true -> appContext.getString(com.pockethub.R.string.follow_org_restricted)
                        // Header absent (uncommon) — fall back to probing whether
                        // the org's public data is reachable anonymously.
                        null -> {
                            val orgReachable = try {
                                publicApi.getFollowers(login, page = 1, perPage = 1)
                                true
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                false
                            }
                            appContext.getString(
                                if (orgReachable) com.pockethub.R.string.follow_org_restricted
                                else com.pockethub.R.string.follow_needs_relogin
                            )
                        }
                    }
                    if (requestId == followActionRequestId && loadedLogin == login) _followMessage.update { msg }
                } else {
                    if (requestId == followActionRequestId && loadedLogin == login) {
                        "HTTP ${resp.code()}: ${resp.message()}".let { m ->
                            _followMessage.update { m }
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (requestId == followActionRequestId && loadedLogin == login) {
                    _followMessage.update { e.userMessage("Network error") }
                }
            } finally {
                if (requestId == followActionRequestId) _followActionInProgress.update { false }
            }
        }
    }

    /** Load followers + following lists (shown in a bottom sheet). */
    fun loadFollowLists(force: Boolean = false) {
        val login = loadedLogin ?: return
        if (!force && followListsLoadedLogin == login) return
        if (followListsJob?.isActive == true) return
        val requestId = ++followListsRequestId
        followListsJob = viewModelScope.launch {
            _isLoadingFollowLists.value = true
            _followListsFailed.value = false
            _followListsError.value = null
            try {
                // The two lists are independent. Fetch them together so opening
                // the sheet waits for one network round instead of two serial
                // endpoint pairs (auth + anonymous fallback each).
                coroutineScope {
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
                    if (requestId != followListsRequestId || loadedLogin != login) return@coroutineScope
                    _followers.value = f1 ?: emptyList()
                    _followingList.value = f2 ?: emptyList()
                    val firstError = e1 ?: e2
                    firstError?.let { issueReporter.reportError("UserDetail", "loadFollowLists", it) }
                    _followListsFailed.value = firstError != null
                    _followListsError.value = firstError?.userMessage("Couldn't load follow lists")
                    // Distinguish "check your network" from a permission problem:
                    // GitHub signals OAuth-scope / org-restriction denials with
                    // 403/404, network failures arrive as IOException.
                    _followListsPermission.value = firstError is retrofit2.HttpException &&
                        (firstError as retrofit2.HttpException).code() in intArrayOf(403, 404)
                    // A partial failure must remain retryable. The successful
                    // side is still shown immediately, while the failed side
                    // can be fetched again from the sheet's Retry action.
                    followListsLoadedLogin = login.takeIf { firstError == null }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (requestId == followListsRequestId) _isLoadingFollowLists.value = false
            }
        }
    }

    fun refresh() {
        loadedLogin?.let { loadUser(it, force = true) }
    }
}
