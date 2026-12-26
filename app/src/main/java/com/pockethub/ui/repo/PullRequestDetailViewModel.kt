package com.pockethub.ui.repo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pockethub.data.remote.AccountRepository
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Aggregated CI status for the PR head SHA. Rendered as a one-line banner. */
sealed interface CheckSummary {
    /** No check runs returned by GitHub — usually means CI is not set up on this repo. */
    data object NONE : CheckSummary
    data class Passed(val passed: Int, val total: Int) : CheckSummary
    data class Failed(val failed: Int, val total: Int) : CheckSummary
    data class Pending(val pending: Int, val total: Int) : CheckSummary
}

@HiltViewModel
class PullRequestDetailViewModel @Inject constructor(
    internal val issueReporter: com.pockethub.data.reporting.IssueReporter,
    internal val api: GitHubApi,
    internal val accounts: AccountRepository,
) : ViewModel() {

    internal val reads = PullRequestDetailLoadState(viewModelScope, api) { action, error ->
        issueReporter.reportError("PullRequestDetail", action, error)
    }

    internal val _pr = reads.pr
    val pr: StateFlow<GitHubApi.PullRequest?> = _pr

    val files = reads.files.asStateFlow()
    val filesError = reads.filesError.asStateFlow()
    val isLoadingFiles = reads.filesLoading.asStateFlow()

    internal val _reviewComments = reads.reviewComments
    val reviewComments = _reviewComments.asStateFlow()
    val reviewCommentsError = reads.reviewCommentsError.asStateFlow()
    val threadsError = reads.threadsError.asStateFlow()

    internal val _isSendingLineComment = MutableStateFlow(false)
    val isSendingLineComment: StateFlow<Boolean> = _isSendingLineComment.asStateFlow()

    internal val _reviews = reads.reviews
    val reviews = _reviews.asStateFlow()
    val reviewsError = reads.reviewsError.asStateFlow()
    val isLoadingReviews = reads.reviewsLoading.asStateFlow()

    /**
     * PR review thread state, keyed by the comment id of the first / root comment of each thread.
     *
     * Filled lazily by [fetchThreadState]; holds the GraphQL thread node id and the
     * resolved flag (only available via GraphQL — REST `ReviewComment` has neither).
     * This is an in-memory cache — never persisted. Refreshed on PR refresh or on
     * resolve mutation failure.
     */
    internal val _threadState = reads.threads
    val threadState: StateFlow<Map<Long, ThreadInfo>> = _threadState

    /** Hit-map of comment ids currently mutating (edit / delete / resolve). */
    internal val _busyReviewComments = MutableStateFlow<Set<Long>>(emptySet())
    val busyReviewComments: StateFlow<Set<Long>> = _busyReviewComments

    /** Last error encountered while mutating inline review comments (edit / reply / resolve / delete). */
    internal val _inlineCommentError = MutableStateFlow<String?>(null)
    val inlineCommentError: StateFlow<String?> = _inlineCommentError

    internal val _comments = reads.comments
    val comments = _comments.asStateFlow()
    val commentsError = reads.commentsError.asStateFlow()
    val isLoadingComments = reads.commentsLoading.asStateFlow()
    val hasMoreComments = reads.hasMoreComments.asStateFlow()
    val events = reads.events.asStateFlow()
    val eventsError = reads.eventsError.asStateFlow()
    val isLoadingEvents = reads.eventsLoading.asStateFlow()
    val isLoading = reads.loading.asStateFlow()
    val error = reads.error.asStateFlow()

    internal val _isMerging = MutableStateFlow(false)
    val isMerging: StateFlow<Boolean> = _isMerging.asStateFlow()

    internal val _mergeResult = MutableStateFlow<String?>(null)
    val mergeResult: StateFlow<String?> = _mergeResult

    internal val _isSendingReview = MutableStateFlow(false)
    val isSendingReview: StateFlow<Boolean> = _isSendingReview.asStateFlow()

    internal val _reviewResult = MutableStateFlow<String?>(null)
    val reviewResult: StateFlow<String?> = _reviewResult

    internal val _isSendingComment = MutableStateFlow(false)
    val isSendingComment: StateFlow<Boolean> = _isSendingComment.asStateFlow()

    internal val _commentError = MutableStateFlow<String?>(null)
    val commentError: StateFlow<String?> = _commentError

    /** True while a close / reopen request is in flight. */
    internal val _isTogglingState = MutableStateFlow(false)
    val isTogglingState: StateFlow<Boolean> = _isTogglingState.asStateFlow()

    /** Last close/reopen PR status feedback (success / failure). */
    internal val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage

    fun clearActionMessage() { _actionMessage.update { null } }

    internal val _reviewerWorking = MutableStateFlow<Boolean>(false)
    val reviewerWorking: StateFlow<Boolean> = _reviewerWorking.asStateFlow()

    internal val _reviewerError = MutableStateFlow<String?>(null)
    val reviewerError: StateFlow<String?> = _reviewerError.asStateFlow()

    fun clearReviewerError() { _reviewerError.update { null } }

    internal val _viewerReactions = MutableStateFlow<Map<Long, Map<String, Long>>>(emptyMap())
    val viewerReactions: StateFlow<Map<Long, Map<String, Long>>> = _viewerReactions

    internal val _busyComments = MutableStateFlow<Set<Long>>(emptySet())
    val busyComments: StateFlow<Set<Long>> = _busyComments

    internal val _currentLogin = MutableStateFlow<String?>(null)
    val currentLogin: StateFlow<String?> = _currentLogin.asStateFlow()

    internal val loadedOwner get() = reads.key?.owner
    internal val loadedRepo get() = reads.key?.repo
    internal val loadedNumber get() = reads.key?.number
    internal val reactionJobs = mutableMapOf<Long, kotlinx.coroutines.Job>()
    internal val loadedReactions = mutableSetOf<Long>()
    internal val reactionPermits = kotlinx.coroutines.sync.Semaphore(4)
    fun commentReactionState(commentId: Long) = kotlinx.coroutines.flow.combine(
        _viewerReactions.map { it[commentId].orEmpty() }.distinctUntilChanged(),
        _busyComments.map { commentId in it }.distinctUntilChanged(),
    ) { reactions, busy -> reactions to busy }

    init {
        viewModelScope.launch { _currentLogin.value = accounts.getActiveLogin().takeIf { it.isNotBlank() } }
    }

    val readRevision = reads.revision.asStateFlow()

    fun loadPullRequest(owner: String, repo: String, number: Int, force: Boolean = false) {
        val previousKey = reads.key
        val previous = reads.generation
        reads.load(owner, repo, number, force)
        if (previous != reads.generation) {
            reactionJobs.values.toList().forEach { it.cancel() }
            reactionJobs.clear()
            loadedReactions.clear()
            _viewerReactions.value = emptyMap()
            if (previousKey != reads.key) {
                _busyComments.value = emptySet()
                _busyReviewComments.value = emptySet()
                _commentError.value = null
                _inlineCommentError.value = null
            }
        }
    }

    fun loadFiles() {
        reads.loadFiles()
        reads.loadReviewComments()
        reads.loadThreads()
    }
    fun loadReviews() = reads.loadReviews()
    fun loadComments() = reads.loadComments()
    fun loadMoreComments() = reads.loadComments(more = true)
    fun loadEvents() = reads.loadEvents()
    fun retryFiles() = reads.loadFiles(force = true)
    fun retryReviews() = reads.loadReviews(force = true)
    fun retryReviewComments() {
        reads.loadReviewComments(force = true)
        reads.loadThreads(force = true)
    }
    fun retryComments() = reads.retryComments()
    fun retryEvents() = reads.loadEvents(force = true)

    val checkRuns = reads.checkRuns.asStateFlow()
    val isLoadingCheckRuns = reads.checksLoading.asStateFlow()
    fun refreshCheckRuns() = reads.loadChecks(force = true)

    fun loadCommentReactions(commentId: Long) {
        val key = reads.key ?: return
        val login = _currentLogin.value?.takeIf { it.isNotBlank() } ?: return
        val comment = _comments.value.firstOrNull { it.id == commentId } ?: return
        if ((comment.reactions?.totalCount ?: 0) == 0 || commentId in loadedReactions || commentId in reactionJobs) return
        val generation = reads.generation
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                reactionPermits.acquire()
                try {
                    val reactions = api.listIssueCommentReactions(key.owner, key.repo, commentId)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (generation == reads.generation && reads.key == key && _comments.value.any { it.id == commentId }) {
                        val mine = reactions.filter { it.user?.login == login }.associate { it.content to it.id }
                        _viewerReactions.update { it + (commentId to mine) }
                        loadedReactions += commentId
                    }
                } finally {
                    reactionPermits.release()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == reads.generation) issueReporter.reportError("PullRequestDetail", "loadCommentReactions", e)
            } finally {
                if (reactionJobs[commentId] === kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]) reactionJobs.remove(commentId)
            }
        }
        reactionJobs[commentId] = job
        job.start()
    }

    /** Computes the headline status from a list of check runs. */
    internal fun summarize(runs: List<GitHubApi.CheckRun>): CheckSummary {
        if (runs.isEmpty()) return CheckSummary.NONE
        val total = runs.size
        val passed = runs.count { it.status == "completed" && it.conclusion == "success" }
        val failed = runs.count { it.status == "completed" && it.conclusion in FAILED_CONCLUSIONS }
        val neutral = runs.count { it.status == "completed" && it.conclusion in NEUTRAL_CONCLUSIONS }
        val pending = total - passed - failed - neutral

        return when {
            failed > 0 -> CheckSummary.Failed(failed = failed, total = total)
            pending > 0 -> CheckSummary.Pending(pending = pending, total = total)
            passed + neutral == total -> CheckSummary.Passed(passed = passed, total = total)
            else -> CheckSummary.Pending(pending = total - passed - neutral, total = total)
        }
    }

    /** Conclusions that should appear red on the PR check summary. */
    internal val FAILED_CONCLUSIONS = setOf("failure", "cancelled", "timed_out", "action_required")
    /** Conclusions that are non-passing but also non-failing (skipped/neutral/stale). */
    internal val NEUTRAL_CONCLUSIONS = setOf("neutral", "skipped", "stale")

    fun clearMergeResult() { _mergeResult.update { null } }
    fun clearReviewResult() { _reviewResult.update { null } }
    fun clearCommentError() { _commentError.update { null } }

    fun retry(owner: String, repo: String, number: Int) = loadPullRequest(owner, repo, number, force = true)
}

/** Meta state for one review thread, used by R3 resolve/unresolve. */
data class ThreadInfo(val threadId: String, val isResolved: Boolean)
