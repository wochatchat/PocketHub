package com.pockethub.ui.curated

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols
import java.util.Locale
import javax.inject.Inject

/**
 * One "good first issue" row on the curated Profile tab. Only the fields the
 * row renders are kept so the list stays flat and cheap to diff.
 */
data class CuratedTask(
    val id: Long,
    val number: Int,
    val title: String,
    val repoFullName: String,
    val owner: String,
    val repo: String,
    val labelName: String?,
    val labelColor: String?,
    val comments: Int,
    val createdAt: String?,
)

/**
 * Small read-only helper view model for the curated profile: pulls a handful
 * of beginner-friendly open issues so the "prize shelf" (first issues) has
 * real data. It deliberately shares nothing with ProfileViewModel, which is a
 * large stateful screen VM and only needs its own public search for the feed.
 */
@HiltViewModel
class CuratedTaskViewModel @Inject constructor(
    private val api: GitHubApi,
) : ViewModel() {

    private val _tasks = MutableStateFlow<List<CuratedTask>>(emptyList())
    val tasks: StateFlow<List<CuratedTask>> = _tasks

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed

    private var job: kotlinx.coroutines.Job? = null
    private var loaded = false

    /** Load once per VM lifetime; callers may pass force to retry after a failure. */
    fun load(force: Boolean = false) {
        if (!force && (loaded || job?.isActive == true)) return
        job?.cancel()
        job = viewModelScope.launch {
            _isLoading.value = true
            _failed.value = false
            try {
                // Least-recently-touched asks first so stale requests surface.
                val result = api.searchIssues(
                    query = "label:\"good first issue\" state:open is:issue no:assignee",
                    sort = "updated",
                    order = "asc",
                    perPage = 12,
                )
                _tasks.value = result.items.mapNotNull { issue ->
                    val (owner, repo) = curatedIssueOwnerRepo(issue) ?: return@mapNotNull null
                    val label = issue.labels.firstOrNull { it.name.equals("good first issue", ignoreCase = true) }
                        ?: issue.labels.firstOrNull()
                    CuratedTask(
                        id = issue.id,
                        number = issue.number,
                        title = issue.title,
                        repoFullName = "$owner/$repo",
                        owner = owner,
                        repo = repo,
                        labelName = label?.name,
                        labelColor = label?.color,
                        comments = issue.comments,
                        createdAt = issue.createdAt,
                    )
                }
                loaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _failed.value = true
            } finally {
                _isLoading.value = false
            }
        }
    }
}

/**
 * Resolve owner/repo of a search-result issue. GitHub no longer embeds the
 * repository object in /search/issues, so walk the same fallbacks the search
 * screen uses: repository → repository_url → html_url.
 */
internal fun curatedIssueOwnerRepo(issue: com.pockethub.data.model.Issue): Pair<String, String>? {
    issue.repository?.let { return it.owner.login to it.name }
    issue.repositoryUrl?.let { url ->
        Regex("/repos/([^/]+)/([^/?]+)").find(url)?.let { return it.groupValues[1] to it.groupValues[2] }
    }
    issue.htmlUrl?.let { url ->
        Regex("github\\.com/([^/]+)/([^/]+)/(?:issues|pull)").find(url)?.let { return it.groupValues[1] to it.groupValues[2] }
    }
    return null
}

/** Locale-aware short month + day, e.g. "Jan 3" / "1月3日". */
@Composable
internal fun curatedMonthDay(iso: String?): String {
    val parsed = iso?.let { curatedParseIsoDate(it) } ?: return ""
    val ctx = LocalContext.current
    return curatedMonthDayLabel(ctx, parsed.first, parsed.second)
}

internal fun curatedParseIsoDate(iso: String): Pair<Int, Int>? {
    // "2026-12-29T18:23:35Z" — month is 1-based in the returned pair.
    if (iso.length < 10) return null
    val month = iso.substring(5, 7).toIntOrNull() ?: return null
    val day = iso.substring(8, 10).toIntOrNull() ?: return null
    return month to day
}

internal fun curatedMonthDayLabel(context: Context, month: Int, day: Int): String {
    val locale = context.resources.configuration.locales.get(0) ?: Locale.getDefault()
    val monthName = DateFormatSymbols.getInstance(locale).shortMonths.getOrElse(month - 1) { "" }
    return if (locale.language == "zh") "$monthName$day" else "$monthName $day"
}

/** "just now" / "5m" / "3h" / "2d" for compact feed meta rows. */
@Composable
internal fun curatedAgo(iso: String?): String {
    val parsed = iso?.let { curatedParseIsoInstant(it) } ?: return ""
    return curatedAgoSince(parsed)
}

/** Same labels as [curatedAgo] for an epoch-millisecond timestamp (history entries). */
@Composable
internal fun curatedAgoEpoch(epochMs: Long): String = curatedAgoSince(epochMs)

@Composable
private fun curatedAgoSince(parsed: Long): String {
    val minutes = ((System.currentTimeMillis() - parsed) / 60_000L).coerceAtLeast(0L)
    val res = LocalContext.current.resources
    return when {
        minutes < 1 -> res.getString(R.string.curated_ago_now)
        minutes < 60 -> res.getString(R.string.curated_ago_minutes, minutes)
        minutes < 60 * 24 -> res.getString(R.string.curated_ago_hours, minutes / 60)
        else -> res.getString(R.string.curated_ago_days, minutes / (60 * 24))
    }
}

internal fun curatedParseIsoInstant(iso: String): Long? {
    return try {
        // minSdk is 26, so java.time is available without desugaring.
        java.time.Instant.parse(iso).toEpochMilli()
    } catch (_: Exception) {
        null
    }
}
