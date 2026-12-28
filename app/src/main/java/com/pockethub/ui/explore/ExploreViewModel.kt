package com.pockethub.ui.explore

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.model.FeedEvent
import com.pockethub.data.remote.AccountRepository
import com.pockethub.data.remote.feed.DiscoverItem
import com.pockethub.data.remote.feed.FeedSourceOption
import com.pockethub.data.remote.feed.FeedSourceRepository
import com.pockethub.data.remote.feed.FeedSourceService
import com.pockethub.data.remote.feed.FeedTab
import com.pockethub.data.remote.feed.TrendshiftDates
import com.pockethub.data.remote.feed.TrendshiftPeriod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ExploreSection { TRENDING, FEATURED, FOLLOWING }

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val sources: FeedSourceService,
    private val sourceRepo: FeedSourceRepository,
    private val accounts: AccountRepository,
    private val settings: com.pockethub.data.remote.SettingsRepository,
    private val trendshift: com.pockethub.data.remote.feed.TrendshiftRepository,
    private val session: com.pockethub.data.remote.SessionState,
) : ViewModel() {

    /** Guest mode has no account, so the Following section is hidden and
     *  never restored as the active section. */
    val isGuest: StateFlow<Boolean> = session.isGuest.stateIn(
        viewModelScope, SharingStarted.Eagerly, false,
    )

    /** Pinned repos (owner/repo slugs) shown at the top of the Explore tab. */
    val pinnedRepos: StateFlow<List<String>> = settings.pinnedRepos
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun togglePin(slug: String) {
        viewModelScope.launch {
            val current = settings.pinnedRepos.first()
            if (current.contains(slug)) settings.unpinRepo(slug) else settings.pinRepo(slug)
        }
    }

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _section = MutableStateFlow(ExploreSection.TRENDING)
    val section: StateFlow<ExploreSection> = _section.asStateFlow()

    /** Restores the last selected section once; [load] waits on it so the very
     *  first fetch already targets the right feed instead of trending. */
    private val sectionRestored = kotlinx.coroutines.CompletableDeferred<Unit>()
    init {
        viewModelScope.launch {
            sourceRepo.exploreSection.first()
                ?.let { runCatching { ExploreSection.valueOf(it) }.getOrNull() }
                ?.let { _section.value = it }
            // A signed-out user can't have a following feed: fall back to trending.
            if (session.isGuestNow() && _section.value == ExploreSection.FOLLOWING) {
                _section.value = ExploreSection.TRENDING
            }
            sectionRestored.complete(Unit)
        }
    }

    private val _trending = MutableStateFlow<List<DiscoverItem>>(emptyList())
    val trending: StateFlow<List<DiscoverItem>> = _trending

    private val _featured = MutableStateFlow<List<DiscoverItem>>(emptyList())
    val featured: StateFlow<List<DiscoverItem>> = _featured

    private val _feed = MutableStateFlow<List<FeedEvent>>(emptyList())
    val feed: StateFlow<List<FeedEvent>> = _feed

    private val _feedAvailable = MutableStateFlow(true)
    val feedAvailable: StateFlow<Boolean> = _feedAvailable

    /** Currently-configured source option per tab — used by the title chip. */
    val trendingSourceOption: StateFlow<FeedSourceOption> = sourceRepo.configFlow(FeedTab.TRENDING)
        .map { FeedSourceOption.fromId(it.sourceId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FeedSourceOption.GITHUB_SEARCH)

    val featuredSourceOption: StateFlow<FeedSourceOption> = sourceRepo.configFlow(FeedTab.FEATURED)
        .map { FeedSourceOption.fromId(it.sourceId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FeedSourceOption.TRENDSHIFT)

    val followingSourceOption: StateFlow<FeedSourceOption> = sourceRepo.configFlow(FeedTab.FOLLOWING)
        .map { FeedSourceOption.fromId(it.sourceId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FeedSourceOption.GITHUB_EVENTS)

    /** Current trending filters — sourced straight from the persisted config so the
     *  language / time-range chips stay in sync across processes / re-entry. */
    val trendingLang: StateFlow<String> = sourceRepo.configFlow(FeedTab.TRENDING)
        .map { it.trendingLanguage }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "All")

    val trendingRange: StateFlow<String> = sourceRepo.configFlow(FeedTab.TRENDING)
        .map { it.trendingRange }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "Daily")

    /** Trendshift period + language — persisted on the FEATURED tab config. */
    private val _trendshiftLanguages = MutableStateFlow<List<String>>(emptyList())
    val trendshiftLanguages: StateFlow<List<String>> = _trendshiftLanguages.asStateFlow()

    /** Fetch the language list once; the language picker opens lazily. */
    fun ensureTrendshiftLanguages() {
        if (_trendshiftLanguages.value.isNotEmpty()) return
        viewModelScope.launch {
            trendshift.languages()?.let { _trendshiftLanguages.value = it }
        }
    }

    val trendshiftPeriod: StateFlow<String> = sourceRepo.configFlow(FeedTab.FEATURED)
        .map { it.trendshiftPeriod }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "daily")

    val trendshiftLanguage: StateFlow<String> = sourceRepo.configFlow(FeedTab.FEATURED)
        .map { it.trendshiftLanguage }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** Persisted date window key for the current period; blank = "now". */
    val trendshiftDate: StateFlow<String> = sourceRepo.configFlow(FeedTab.FEATURED)
        .map { cfg ->
            TrendshiftDates.sanitize(
                TrendshiftPeriod.fromId(cfg.trendshiftPeriod),
                cfg.trendshiftDate,
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** Komi top charts filters — same pattern as the language/range chips. */
    val komiCategory: StateFlow<String> = sourceRepo.configFlow(FeedTab.TRENDING)
        .map { it.komiCategory }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "trending")

    val komiPlatform: StateFlow<String> = sourceRepo.configFlow(FeedTab.TRENDING)
        .map { it.komiPlatform }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "android")

    private var loadJob: Job? = null
    private var loadRequestId = 0

    fun switchSection(section: ExploreSection) {
        if (_section.value == section) return
        _section.value = section
        viewModelScope.launch { sourceRepo.setExploreSection(section.name) }
        load()
    }

    /** Called by the language / range chips; only meaningful when trending tab is live. */
    fun setTrendingFilters(language: String, range: String) {
        viewModelScope.launch {
            sourceRepo.setTrendingFilters(language, range)
            if (_section.value == ExploreSection.TRENDING) load()
        }
    }

    /** Called by the Komi top charts category / platform chips. */
    fun setKomiFilters(category: String, platform: String) {
        viewModelScope.launch {
            sourceRepo.setKomiOptions(FeedTab.TRENDING, category, platform)
            if (_section.value == ExploreSection.TRENDING) load()
        }
    }

    /**
     * Called by the Trendshift period / date / language controls on the
     * Featured tab. Switching period drops the old window key (a date means
     * something else in another period) — see [setTrendshiftPeriod].
     */
    fun setTrendshiftFilters(period: String, language: String, dateKey: String = trendshiftDate.value) {
        viewModelScope.launch {
            sourceRepo.setTrendshiftOptions(FeedTab.FEATURED, period, language, dateKey)
            if (_section.value == ExploreSection.FEATURED) load()
        }
    }

    /** Switching tier resets the window to "now", same as the site's tier tabs. */
    fun setTrendshiftPeriod(period: String, language: String) {
        setTrendshiftFilters(period, language, "")
    }

    /** Standard load (cache-friendly, prefers hits). User-initiated refresh is [refresh]. */
    private fun launchLoad(forceFresh: Boolean) {
        loadJob?.cancel()
        val requestId = ++loadRequestId
        loadJob = viewModelScope.launch {
            sectionRestored.await()
            _isLoading.update { true }
            _error.update { null }
            try {
                when (_section.value) {
                    ExploreSection.TRENDING -> _trending.value = sources.loadTrending(forceFresh)
                    ExploreSection.FEATURED -> _featured.value = sources.loadFeatured(forceFresh)
                    ExploreSection.FOLLOWING -> loadFollowingFeed(forceFresh)
                }
            } catch (e: Exception) {
                issueReporter.reportError("Explore", "launchLoad", e)
                if (e is kotlinx.coroutines.CancellationException) throw e
                _error.value = e.userMessage("Failed to load feed.")
            } finally {
                if (requestId == loadRequestId) _isLoading.value = false
            }
        }
    }

    /** Standard cache-friendly load. */
    fun load() = launchLoad(forceFresh = false)

    /** Forces a fresh fetch for the active section, including pull-to-refresh.
     *  forceFresh must reach the data layer — the following feed goes through
     *  CachedRepository's 5-min TTL cache and would otherwise return stale
     *  content while the pull indicator spins ("fake refresh"). */
    fun refresh() = launchLoad(forceFresh = true)

    private suspend fun loadFollowingFeed(forceFresh: Boolean) {
        val login = accounts.getActiveLogin()
        if (login.isBlank()) {
            _feed.value = emptyList()
            _feedAvailable.value = false
            return
        }
        _feedAvailable.value = true
        _feed.value = sources.loadFollowing(login, perPage = if (forceFresh) 50 else 30, forceFresh = forceFresh)
    }

    fun clearError() { _error.update { null } }
}
