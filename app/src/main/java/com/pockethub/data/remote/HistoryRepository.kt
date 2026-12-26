package com.pockethub.data.remote

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pockethub.data.remote.HistoryRepository.Companion.FILE_NAME
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(FILE_NAME)

/**
 * Recently visited repos, persisted in DataStore.
 * Keeps the latest 50 entries, most-recent first.
 */
@Singleton
class HistoryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val key = stringPreferencesKey("repo_history")

    val history: Flow<List<HistoryEntry>> = context.dataStore.data.map { prefs ->
        prefs[key]?.let { Json.decodeFromString(it) } ?: emptyList()
    }

    suspend fun recordVisit(owner: String, repo: String, snapshot: HistoryEntry? = null) {
        context.dataStore.edit { prefs ->
            val current = prefs[key]?.let { Json.decodeFromString<List<HistoryEntry>>(it) } ?: emptyList()
            val trimmed = current.filterNot { it.owner == owner && it.repo == repo }
            val updated = listOf((snapshot ?: HistoryEntry(owner, repo, System.currentTimeMillis()))
                .copy(owner = owner, repo = repo, visitedAt = System.currentTimeMillis())) + trimmed
            prefs[key] = Json.encodeToString(updated.take(MAX_ENTRIES))
        }
    }

    suspend fun remove(owner: String, repo: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[key]?.let { Json.decodeFromString<List<HistoryEntry>>(it) } ?: emptyList()
            prefs[key] = Json.encodeToString(current.filterNot { it.owner == owner && it.repo == repo })
        }
    }

    suspend fun clear() {
        context.dataStore.edit { prefs -> prefs[key] = Json.encodeToString(emptyList<HistoryEntry>()) }
    }

    // ── Search history ─────────────────────────────────────────────

    private val searchKey = stringPreferencesKey("search_history")

    /** Search queries the user submitted, most-recent first. */
    val searchHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[searchKey]?.let { Json.decodeFromString(it) } ?: emptyList()
    }

    /** Persist a submitted query. Blank queries are ignored; a repeat moves to the top. */
    suspend fun recordSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[searchKey]?.let { Json.decodeFromString<List<String>>(it) } ?: emptyList()
            val updated = listOf(q) + current.filterNot { it.equals(q, ignoreCase = true) }
            prefs[searchKey] = Json.encodeToString(updated.take(MAX_SEARCH_ENTRIES))
        }
    }

    suspend fun removeSearch(query: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[searchKey]?.let { Json.decodeFromString<List<String>>(it) } ?: emptyList()
            prefs[searchKey] = Json.encodeToString(current.filterNot { it == query })
        }
    }

    suspend fun clearSearchHistory() {
        context.dataStore.edit { prefs -> prefs[searchKey] = Json.encodeToString(emptyList<String>()) }
    }

    companion object {
        internal const val FILE_NAME = "pockethub_history"
        private const val MAX_ENTRIES = 50
        private const val MAX_SEARCH_ENTRIES = 30
    }
}

@Serializable
data class HistoryEntry(
    val owner: String,
    val repo: String,
    val visitedAt: Long,
    // Snapshot fields so the history list can render rich rows without
    // re-fetching every repo. Optional → old entries decode fine.
    val avatarUrl: String? = null,
    val description: String? = null,
    val stars: Int? = null,
    val forks: Int? = null,
    val language: String? = null,
)
