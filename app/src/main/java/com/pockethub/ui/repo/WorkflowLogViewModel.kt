package com.pockethub.ui.repo

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pockethub.data.remote.GitHubApi
import com.pockethub.util.getCappedText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.OffsetDateTime
import javax.inject.Inject

/**
 * Max log text kept in memory (~2MB). Larger logs are tail-truncated with a
 * banner — full raw output stays reachable via share/download.
 */
private const val MAX_LOG_CHARS = 2_000_000

/**
 * A job-log line starts with a UTC timestamp,
 * e.g. "2026-09-01T07:07:53.6688726Z Current runner version: …".
 */
private val LOG_TS = Regex("^(\\d{4}-\\d{2}-\\d{2}T[\\d:.]+Z)")

/**
 * One collapsible step section of a job log. [startLine]/[endLine] are indices
 * into [ParsedLog.lines] (end exclusive).
 */
data class LogSection(
    val number: Int,
    val name: String,
    val status: String?,
    val conclusion: String?,
    val startLine: Int,
    val endLine: Int,
    val durationMs: Long?,
)

data class ParsedLog(
    /** Original text (≤[MAX_LOG_CHARS] chars) — used by share/copy/download. */
    val raw: String,
    /** Display lines: raw lines with the timestamp prefix stripped. */
    val lines: List<String>,
    /** Per-line epoch millis; carried forward for lines without a timestamp. */
    val epochMs: List<Long>,
    val sections: List<LogSection>,
    val truncated: Boolean,
)

/** Thrown when the job has no log (queued, expired retention, fork-run not approved). */
private class JobLogUnavailable : Exception()

@HiltViewModel
class WorkflowLogViewModel @Inject constructor(
    private val api: GitHubApi,
    savedStateHandle: SavedStateHandle,
    @javax.inject.Named("publicOkHttp") private val http: OkHttpClient,
) : ViewModel() {

    private val owner: String = savedStateHandle["owner"] ?: ""
    private val repo: String = savedStateHandle["repo"] ?: ""
    private val runId: Long = savedStateHandle["runId"] ?: 0L
    val initialJobId: Long = savedStateHandle["jobId"] ?: 0L

    /**
     * The injected no-auth client is used for the pre-signed blob URL. The
     * main DI client attaches a GitHub Bearer token to every host; Azure blob
     * storage rejects that foreign Authorization header. Reusing the public
     * client also keeps log polling on one connection pool.
     */

    data class UiState(
        val jobs: List<GitHubApi.WorkflowJob> = emptyList(),
        val jobId: Long = 0L,
        val parsed: ParsedLog? = null,
        val loading: Boolean = false,
        val refreshing: Boolean = false,
        val error: String? = null,
        val notFound: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState(jobId = initialJobId))
    val state = _state.asStateFlow()

    /** Expanded step numbers — kept in the VM so it survives rotation. */
    val expandedSteps = MutableStateFlow<Set<Int>>(emptySet())

    fun toggleStep(number: Int) {
        expandedSteps.value = if (number in expandedSteps.value) expandedSteps.value - number else expandedSteps.value + number
    }

    fun setExpanded(numbers: Set<Int>) {
        expandedSteps.value = numbers
    }

    fun currentJob(): GitHubApi.WorkflowJob? = _state.value.jobs.firstOrNull { it.id == _state.value.jobId }

    private var loadJob: Job? = null
    private var requestId = 0L

    init {
        load(initialJobId)
    }

    /** Keep one request in flight; changing jobs cancels the previous download. */
    fun load(jobId: Long, silent: Boolean = false): Job {
        if (_state.value.jobId == jobId && loadJob?.isActive == true) return loadJob!!
        val request = ++requestId
        loadJob?.cancel()
        val switchingJob = _state.value.jobId != jobId
        if (switchingJob) expandedSteps.value = emptySet()
        _state.update {
            it.copy(
                loading = !silent,
                refreshing = silent && !switchingJob && it.parsed != null,
                parsed = if (switchingJob) null else it.parsed,
                error = null,
                notFound = false,
                jobId = jobId,
            )
        }
        return viewModelScope.launch {
            try {
                val jobs = try {
                    api.getWorkflowRunJobs(owner, repo, runId).jobs
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Cached metadata can still locate the selected job during
                    // a transient refresh failure. First-load errors stay visible.
                    _state.value.jobs.ifEmpty { throw e }
                }
                currentCoroutineContext().ensureActive()
                if (request != requestId) return@launch
                // Publish statuses even when this job has no downloadable log yet.
                _state.update { it.copy(jobs = jobs) }
                val parsed = jobs.firstOrNull { it.id == jobId }?.let { fetchLog(it) }
                currentCoroutineContext().ensureActive()
                if (request != requestId) return@launch
                _state.update {
                    it.copy(loading = false, refreshing = false, parsed = parsed, notFound = parsed == null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: JobLogUnavailable) {
                if (request == requestId) {
                    _state.update { it.copy(loading = false, refreshing = false, parsed = null, notFound = true) }
                }
            } catch (e: Exception) {
                if (request == requestId) {
                    _state.update { it.copy(loading = false, refreshing = false, error = e.message ?: "error") }
                }
            }
        }.also { loadJob = it }
    }

    fun refresh(): Job = load(_state.value.jobId, silent = true)

    /** Fresh signed URL for download — the earlier one may be near expiry. */
    suspend fun freshLocation(): String? {
        val jobId = _state.value.jobId
        return try {
            api.getWorkflowJobLogsUrl(owner, repo, jobId).headers()["Location"]
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchLog(job: GitHubApi.WorkflowJob): ParsedLog {
        val resp = api.getWorkflowJobLogsUrl(owner, repo, job.id)
        val location = resp.headers()["Location"]
        if (resp.code() !in 300..399 || location.isNullOrBlank()) throw JobLogUnavailable()
        val request = Request.Builder().url(location).build()
        // One extra character distinguishes a full log from a capped prefix.
        val text = http.getCappedText(request, MAX_LOG_CHARS + 1) ?: throw JobLogUnavailable()
        return withContext(Dispatchers.Default) {
            currentCoroutineContext().ensureActive()
            parseLog(text.take(MAX_LOG_CHARS), text.length > MAX_LOG_CHARS, job)
        }
    }

    companion object {
        /**
         * Slice a raw job log into per-step sections. GitHub has no per-step log
         * endpoint — the web UI slices the same job log client-side; we do the
         * same by anchoring each step at the first log line whose timestamp is
         * ≥ the step's started_at (lines carry their own UTC timestamp prefix).
         * Lines with no timestamp stick to the previous anchor.
         */
        fun parseLog(raw: String, truncated: Boolean, job: GitHubApi.WorkflowJob): ParsedLog {
            val epoch = ArrayList<Long>()
            val display = ArrayList<String>()
            var last = 0L
            // Stream lines once: avoid retaining raw-line lists and matching
            // every timestamp twice when a live log is refreshed.
            for (rawLine in raw.splitToSequence('\n')) {
                val line = rawLine.removeSuffix("\r").removePrefix("\uFEFF")
                val match = LOG_TS.find(line)
                val parsed = match?.let {
                    runCatching { OffsetDateTime.parse(it.groupValues[1]).toInstant().toEpochMilli() }.getOrNull()
                }
                if (parsed != null) last = parsed
                epoch.add(last)
                display.add(if (match == null) line else line.substring(match.value.length))
            }

            val steps = job.steps
            val sections = ArrayList<LogSection>(steps.size + 1)
            if (steps.isEmpty()) {
                sections.add(LogSection(-1, "", job.status, job.conclusion, 0, display.size, jobDuration(job)))
            } else {
                // Anchors: first line at/after each step's started_at. Steps
                // without started_at (queued/skipped) become empty sections so
                // the timeline still shows them.
                val boundaries = ArrayList<Int>(steps.size)
                var cursor = 0
                for (step in steps) {
                    val startMs = step.startedAt?.let { ms(it) } ?: -1L
                    if (startMs < 0) {
                        boundaries.add(cursor)
                        continue
                    }
                    var i = cursor
                    while (i < epoch.size && epoch[i] < startMs) i++
                    cursor = i
                    boundaries.add(cursor)
                }
                for ((idx, step) in steps.withIndex()) {
                    val start = if (idx == 0) 0 else boundaries[idx]
                    val end = if (idx + 1 < steps.size) maxOf(start, boundaries[idx + 1]) else maxOf(start, display.size)
                    val duration = if (step.startedAt != null && step.completedAt != null) {
                        (ms(step.completedAt) - ms(step.startedAt)).coerceAtLeast(0)
                    } else null
                    sections.add(
                        LogSection(
                            number = step.number,
                            name = step.name,
                            status = step.status,
                            conclusion = step.conclusion,
                            startLine = start,
                            endLine = end,
                            durationMs = duration,
                        )
                    )
                }
            }
            return ParsedLog(raw, display, epoch, sections, truncated)
        }

        private fun ms(iso: String): Long =
            runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrDefault(0L)

        private fun jobDuration(job: GitHubApi.WorkflowJob): Long? =
            if (job.startedAt != null && job.completedAt != null) (ms(job.completedAt) - ms(job.startedAt)).coerceAtLeast(0) else null

        /** "12s" / "3m 05s" / "1h 04m" — compact for chips and headers. */
        fun formatMs(ms: Long?): String {
            if (ms == null) return ""
            val s = ms / 1000
            return when {
                s < 60 -> "${s}s"
                s < 3600 -> "${s / 60}m ${String.format("%02d", s % 60)}s"
                else -> "${s / 3600}h ${String.format("%02d", (s % 3600) / 60)}m"
            }
        }
    }
}
