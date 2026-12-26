package com.pockethub.data.remote.feed

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.feedSourceDataStore: DataStore<Preferences> by preferencesDataStore("pockethub_feed_sources")

/**
 * Per-tab user configuration for the Explore feed sources. Persisted to its
 * own DataStore so the keys never collide with general app settings.
 */
@Singleton
class FeedSourceRepository @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val TRENDING  = stringPreferencesKey("trending_config")
        val FEATURED  = stringPreferencesKey("featured_config")
        val FOLLOWING = stringPreferencesKey("following_config")
        val EXPLORE_SECTION = stringPreferencesKey("explore_section")
    }

    /** Last selected Explore section (trending / featured / following), so the
     *  segmented control survives process death and leaving the tab. */
    val exploreSection: Flow<String?> = context.feedSourceDataStore.data.map { it[Keys.EXPLORE_SECTION] }

    suspend fun setExploreSection(section: String) {
        context.feedSourceDataStore.edit { it[Keys.EXPLORE_SECTION] = section }
    }

    /** Effective config (merging defaults when nothing persisted) for a tab. */
    fun configFlow(tab: FeedTab): Flow<FeedSourceConfig> = context.feedSourceDataStore.data
        .map { prefs -> readConfig(prefs, tab) }

    suspend fun getConfig(tab: FeedTab): FeedSourceConfig =
        configFlow(tab).first()

    suspend fun setConfig(tab: FeedTab, config: FeedSourceConfig) {
        context.feedSourceDataStore.edit { prefs ->
            prefs[keyFor(tab)] = json.encodeToString(config)
        }
    }

    suspend fun setSource(tab: FeedTab, source: FeedSourceOption, customBaseUrl: String = "") {
        val current = getConfig(tab)
        // Re-selecting the same source should not silently erase its custom
        // endpoint. Switching to another source still starts with a clean URL.
        val nextUrl = when {
            !source.urlModifiable -> ""
            current.sourceId == source.id && customBaseUrl.isBlank() -> current.customBaseUrl
            else -> customBaseUrl.trim()
        }
        setConfig(tab, current.copy(sourceId = source.id, customBaseUrl = nextUrl))
    }

    suspend fun setTrendingFilters(language: String, range: String) {
        val current = getConfig(FeedTab.TRENDING)
        setConfig(FeedTab.TRENDING, current.copy(trendingLanguage = language, trendingRange = range))
    }

    /** Persist tunables for the official GitHub Search source on a tab. */
    suspend fun setGithubOptions(
        tab: FeedTab,
        sort: String,
        minStars: Int,
        maxStars: Int,
        includeArchived: Boolean,
    ) {
        val current = getConfig(tab)
        setConfig(
            tab,
            current.copy(
                githubSort = sort,
                githubMinStars = minStars.coerceAtLeast(0),
                githubMaxStars = maxStars.coerceAtLeast(minStars.coerceAtLeast(0)),
                githubIncludeArchived = includeArchived,
            ),
        )
    }

    /** Persist category/platform for the Komi top charts source on a tab. */
    suspend fun setKomiOptions(tab: FeedTab, category: String, platform: String) {
        val current = getConfig(tab)
        setConfig(tab, current.copy(komiCategory = category, komiPlatform = platform))
    }

    /** Persist period + language + date window for the Trendshift source. */
    suspend fun setTrendshiftOptions(
        tab: FeedTab,
        period: String,
        language: String,
        dateKey: String = "",
    ) {
        val current = getConfig(tab)
        setConfig(
            tab,
            current.copy(
                trendshiftPeriod = period,
                trendshiftLanguage = language,
                trendshiftDate = dateKey,
            ),
        )
    }

    private fun readConfig(prefs: Preferences, tab: FeedTab): FeedSourceConfig {
        val default = FeedSourceConfig(
            sourceId = FeedSourceOption.defaultsFor(tab).id,
            customBaseUrl = "",
            trendingLanguage = "All",
            trendingRange = "Daily",
        )
        val raw = prefs[keyFor(tab)] ?: return default
        val decoded = runCatching { json.decodeFromString<FeedSourceConfig>(raw) }.getOrDefault(default)
        // Sources pruned from a tab's option list (e.g. old installs that had
        // OSS Insight on Trending) — the id no longer exists — fall back to the tab
        // default so users are
        // never stuck on a source the settings screen no longer shows.
        return if (FeedSourceOption.optionsFor(tab).any { it.id == decoded.sourceId }) decoded
        else decoded.copy(sourceId = default.sourceId, customBaseUrl = "")
    }

    private fun keyFor(tab: FeedTab): Preferences.Key<String> = when (tab) {
        FeedTab.TRENDING  -> Keys.TRENDING
        FeedTab.FEATURED  -> Keys.FEATURED
        FeedTab.FOLLOWING -> Keys.FOLLOWING
    }
}
