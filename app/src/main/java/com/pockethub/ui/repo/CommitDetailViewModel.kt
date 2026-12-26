package com.pockethub.ui.repo

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CommitDetailViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
) : ViewModel() {

    private val reads = CommitDetailLoadState(viewModelScope, api) { action, error ->
        issueReporter.reportError("CommitDetail", action, error)
    }
    private val _commit = reads.commit
    val commit: StateFlow<GitHubApi.CommitDetail?> = _commit.asStateFlow()
    val readRevision = reads.revision.asStateFlow()

    val isLoading: StateFlow<Boolean> = reads.loading.asStateFlow()
    val error: StateFlow<String?> = reads.error.asStateFlow()
    val comments: StateFlow<List<GitHubApi.CommitComment>> = reads.comments.asStateFlow()
    val commentsError: StateFlow<String?> = reads.commentsError.asStateFlow()
    val isLoadingComments: StateFlow<Boolean> = reads.commentsLoading.asStateFlow()
    val hasMoreComments: StateFlow<Boolean> = reads.hasMoreComments.asStateFlow()

    private val _isSendingComment = MutableStateFlow(false)
    val isSendingComment: StateFlow<Boolean> = _isSendingComment.asStateFlow()

    private val _commentError = MutableStateFlow<String?>(null)
    val commentError: StateFlow<String?> = _commentError.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage

    /**
     * Repository record for the loaded commit — fetched once alongside the
     * commit so the screen can decide whether to show the "revert" button
     * (needs the default branch name + the authenticated user's push
     * permission). `null` until [load] completes the parallel repo fetch.
     */
    private val _repoInfo = reads.repoInfo
    val repoInfo: StateFlow<com.pockethub.data.model.Repository?> = _repoInfo.asStateFlow()

    /** True while a revert-to-parent request is in flight. */
    private val _isReverting = MutableStateFlow(false)
    val isReverting: StateFlow<Boolean> = _isReverting.asStateFlow()

    fun load(owner: String, repo: String, sha: String) {
        val previousKey = reads.key
        reads.load(owner, repo, sha)
        if (previousKey != reads.key) {
            _actionMessage.value = null
            _commentError.value = null
        }
    }

    fun retry(owner: String, repo: String, sha: String) = reads.load(owner, repo, sha, force = true)

    fun loadComments() = reads.loadComments()
    fun loadMoreComments() = reads.loadComments(more = true)
    fun retryComments() = reads.retryComments()

    /**
     * Post a top-level commit comment (no positional info). Mirrors GitHub web's
     * "Comment on this commit" footer — used to leave a general remark about the
     * whole commit, not tied to a specific file line.
     */
    fun postComment(owner: String, repo: String, sha: String, body: String, onSuccess: () -> Unit = {}) =
        sendComment(CommitDetailLoadState.Key(owner, repo, sha), GitHubApi.CommitCommentCreate(body = body),
            "postComment", "Comment added", "Failed to post comment", onSuccess)

    fun postLineComment(
        owner: String, repo: String, sha: String, path: String, line: Int, body: String,
        onSuccess: () -> Unit = {},
    ) = sendComment(CommitDetailLoadState.Key(owner, repo, sha),
        GitHubApi.CommitCommentCreate(body = body, path = path, line = line),
        "postLineComment", "Line comment added", "Failed to post line comment", onSuccess)

    private fun sendComment(
        key: CommitDetailLoadState.Key,
        request: GitHubApi.CommitCommentCreate,
        action: String,
        message: String,
        failure: String,
        onSuccess: () -> Unit,
    ) {
        if (request.body.isBlank() || _isSendingComment.value || reads.key != key) return
        _isSendingComment.value = true
        _commentError.value = null
        viewModelScope.launch {
            try {
                val created = api.createCommitComment(key.owner, key.repo, key.sha, request)
                currentCoroutineContext().ensureActive()
                if (reads.key == key) {
                    reads.addComment(key, created)
                    _actionMessage.value = message
                    onSuccess()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (reads.key == key) {
                    issueReporter.reportError("CommitDetail", action, e)
                    _commentError.value = e.userMessage(failure)
                }
            } finally {
                _isSendingComment.value = false
            }
        }
    }

    fun clearActionMessage() { _actionMessage.update { null } }
    fun clearCommentError() { _commentError.update { null } }

    /**
     * Roll the repository's default branch back one step: move the branch ref to
     * this commit's first parent, discarding this commit (and anything after it
     * on the default branch). This mirrors `git reset --hard HEAD~1` on the
     * default branch rather than `git revert` — it actually drops the commit,
     * so it only makes sense on the user's own repo where they have push rights.
     *
     * Requires the commit to have at least one parent (initial commits cannot be
     * reverted this way) and the authenticated user to have push permission,
     * which the screen gates on before enabling the button.
     *
     * @return `null` on success, an error message string on failure (the screen
     * shows it via snackbar).
     */
    suspend fun revert(owner: String, repo: String, sha: String): String? {
        if (reads.key != CommitDetailLoadState.Key(owner, repo, sha)) return "Commit info not loaded yet."
        if (_isReverting.value) return null
        val parentSha = _commit.value?.parents?.firstOrNull()?.sha
            ?: return "This commit has no parent to revert to."
        val branch = _repoInfo.value?.defaultBranch
            ?: return "Repository info not loaded yet."
        _isReverting.update { true }
        try {
            val resp = api.updateRef(owner, repo, "heads/$branch", GitHubApi.UpdateRefRequest(parentSha, force = true))
            if (resp.isSuccessful) return null
            return "Revert failed: HTTP ${resp.code()}"
        } catch (e: Exception) {
            issueReporter.reportError("CommitDetail", "revert", e)
            if (e is kotlinx.coroutines.CancellationException) throw e
            return e.userMessage("Revert failed")
        } finally {
            _isReverting.update { false }
        }
    }
}
