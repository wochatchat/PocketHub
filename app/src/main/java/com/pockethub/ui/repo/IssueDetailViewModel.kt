package com.pockethub.ui.repo

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.model.Issue
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.pockethub.data.remote.AccountRepository
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class IssueDetailViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
    private val accounts: AccountRepository,
    private val attachmentUploader: com.pockethub.data.remote.AttachmentUploader,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
) : ViewModel() {
    private val reads = IssueDetailLoadState(viewModelScope, api) { action, error ->
        issueReporter.reportError("IssueDetail", action, error)
    }
    private val _issue = reads.issue
    val issue: StateFlow<Issue?> = _issue
    private val _comments = reads.comments
    val comments: StateFlow<List<GitHubApi.IssueComment>> = _comments
    val repositoryLabels = reads.labels.asStateFlow()
    val milestones = reads.milestones.asStateFlow()
    val assignableUsers = reads.assignees.asStateFlow()
    val isLoading = reads.loading.asStateFlow()
    val metadataLoading = reads.metadataLoading.asStateFlow()
    val metadataError = reads.metadataError.asStateFlow()
    private val _isSendingComment = MutableStateFlow(false)
    val isSendingComment = _isSendingComment.asStateFlow()
    private val _isTogglingState = MutableStateFlow(false)
    val isTogglingState = _isTogglingState.asStateFlow()
    private val _isSaving = MutableStateFlow(false)
    val isSaving = _isSaving.asStateFlow()

    /** True while a lock / unlock request is in flight. */
    private val _isLocking = MutableStateFlow(false)
    val isLocking = _isLocking.asStateFlow()
    val error = reads.error.asStateFlow()
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage

    /** Tracks per-comment reaction ownership so chips render as toggled. */
    private val _viewerReactions = MutableStateFlow<Map<Long, Map<String, Long>>>(emptyMap())
    val viewerReactions: StateFlow<Map<Long, Map<String, Long>>> = _viewerReactions

    /** Comments currently being mutated (saved/deleted/reacted) — disables chip menu. */
    private val _busyComments = MutableStateFlow<Set<Long>>(emptySet())
    val busyComments: StateFlow<Set<Long>> = _busyComments

    private val _currentLogin = MutableStateFlow<String?>(null)
    val currentLogin: StateFlow<String?> = _currentLogin

    val hasMoreComments = reads.hasMoreComments.asStateFlow()
    val isLoadingComments = reads.commentsLoading.asStateFlow()
    val isLoadingMoreComments = reads.loadingMoreComments.asStateFlow()
    val commentsError = reads.commentsError.asStateFlow()
    val events = reads.events.asStateFlow()
    val eventsError = reads.eventsError.asStateFlow()

    private val loadedOwner get() = reads.key?.owner
    private val loadedRepo get() = reads.key?.repo
    private val loadedNumber get() = reads.key?.number

    init {
        viewModelScope.launch { _currentLogin.value = accounts.getActiveLogin().takeIf { it.isNotBlank() } }
    }

    fun loadIssue(owner: String, repo: String, number: Int, force: Boolean = false) {
        val previous = reads.generation
        reads.load(owner, repo, number, force)
        if (previous != reads.generation) {
            reactionJobs.values.toList().forEach { it.cancel() }
            reactionJobs.clear()
            loadedReactions.clear()
            _viewerReactions.value = emptyMap()
        }
    }

    fun loadTimelineEvents() = reads.loadEvents()
    fun loadMoreComments() = reads.loadComments(firstPage = false)
    fun retryComments() = reads.retryComments()
    fun loadMetadata(owner: String, repo: String) = reads.loadMetadata(owner, repo)

    private val reactionJobs = mutableMapOf<Long, Job>()
    private val loadedReactions = mutableSetOf<Long>()
    private val reactionPermits = kotlinx.coroutines.sync.Semaphore(4)

    /** Only visible comments need ownership details; counts come with the comment. */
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
                    val list = api.listIssueCommentReactions(key.owner, key.repo, commentId)
                    currentCoroutineContext().ensureActive()
                    if (generation == reads.generation && reads.key == key &&
                        _comments.value.any { it.id == commentId }) {
                        val mine = list.filter { it.user?.login == login }.associate { it.content to it.id }
                        _viewerReactions.update { it + (commentId to mine) }
                        loadedReactions += commentId
                    }
                } finally {
                    reactionPermits.release()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == reads.generation) issueReporter.reportError("IssueDetail", "loadCommentReactions", e)
            } finally {
                if (reactionJobs[commentId] === currentCoroutineContext()[Job]) reactionJobs.remove(commentId)
            }
        }
        reactionJobs[commentId] = job
        job.start()
    }

    fun postComment(body: String, onSuccess: () -> Unit = {}) {
        val owner = loadedOwner ?: return; val repo = loadedRepo ?: return; val number = loadedNumber ?: return
        if (body.isBlank() && attachmentState.attachments.value.isEmpty()) return
        if (_isSendingComment.value) return
        viewModelScope.launch {
            _isSendingComment.value = true; _actionMessage.value = null
            try {
                val attachmentBlock = attachmentState.uploadAll()
                val fullBody = listOfNotNull(
                    body.takeIf { it.isNotBlank() },
                    attachmentBlock?.takeIf { it.isNotBlank() },
                ).joinToString("\n\n")
                val comment = api.createIssueComment(owner, repo, number, GitHubApi.CommentRequest(fullBody))
                _comments.update { it + comment }; _issue.update { it?.copy(comments = it.comments + 1) }
                attachmentState.clearForNext()
                onSuccess()
            } catch (e: Exception) {
                _actionMessage.value = when (e) {
                    is com.pockethub.data.remote.AttachmentUploader.StorageFullException ->
                        appContext.getString(com.pockethub.R.string.attachment_storage_full)
                    is com.pockethub.data.remote.AttachmentUploader.ImageTooLargeException ->
                        formatTooLarge(appContext, e.sizeBytes)
                    is com.pockethub.data.remote.AttachmentUploader.UploadException ->
                        appContext.getString(com.pockethub.R.string.attachment_upload_failed, e.fileName)
                    else -> e.userMessage("Failed to post comment")
                }
            }
            finally { _isSendingComment.value = false }
        }
    }

    private val attachmentState = AttachmentState(appContext, attachmentUploader) { sizeBytes ->
        // Reuse the screen's actionMessage snackbar channel for pick rejections.
        _actionMessage.value = formatTooLarge(appContext, sizeBytes)
    }

    // ── Comment attachments ──────────────────────────────────────────────
    // Same queue as the issue editor (AttachmentState): images upload at
    // submit time to the CF worker, markdown appended to the comment.

    val commentAttachments: kotlinx.coroutines.flow.StateFlow<List<com.pockethub.ui.repo.IssueAttachment>> =
        attachmentState.attachments

    fun addCommentAttachment(uri: android.net.Uri) = attachmentState.add(uri)

    fun removeCommentAttachment(id: Long) = attachmentState.remove(id)

    fun editComment(commentId: Long, newBody: String) {
        val owner = loadedOwner ?: return; val repo = loadedRepo ?: return
        if (newBody.isBlank() || commentId in _busyComments.value) return
        val oldBody = _comments.value.firstOrNull { it.id == commentId }?.body
        viewModelScope.launch {
            _busyComments.update { it + commentId }; _actionMessage.value = null
            try {
                val updated = api.editIssueComment(owner, repo, commentId, GitHubApi.CommentRequest(newBody))
                _comments.update { list -> list.map { if (it.id == commentId) updated else it } }
                _actionMessage.value = "Comment updated"
                // Images dropped by the edit are now unreferenced — clean them up.
                com.pockethub.data.remote.AttachmentLifecycle.cleanupRemoved(
                    attachmentUploader,
                    com.pockethub.data.remote.AttachmentLifecycle.referencedUrls(oldBody) -
                        com.pockethub.data.remote.AttachmentLifecycle.referencedUrls(newBody).toSet(),
                )
            } catch (e: Exception) { _actionMessage.value = e.userMessage("Failed to update comment") }
            finally { _busyComments.update { it - commentId } }
        }
    }

    fun deleteComment(commentId: Long) {
        val owner = loadedOwner ?: return; val repo = loadedRepo ?: return
        if (commentId in _busyComments.value) return
        val oldBody = _comments.value.firstOrNull { it.id == commentId }?.body
        viewModelScope.launch {
            _busyComments.update { it + commentId }; _actionMessage.value = null
            try {
                api.deleteIssueComment(owner, repo, commentId)
                _comments.update { list -> list.filter { it.id != commentId } }
                _issue.update { it?.copy(comments = (it.comments - 1).coerceAtLeast(0)) }
                _viewerReactions.update { it - commentId }
                // The comment is gone — its images have no remaining reference.
                com.pockethub.data.remote.AttachmentLifecycle.cleanupRemoved(
                    attachmentUploader,
                    com.pockethub.data.remote.AttachmentLifecycle.referencedUrls(oldBody),
                )
            } catch (e: Exception) { _actionMessage.value = e.userMessage("Failed to delete comment") }
            finally { _busyComments.update { it - commentId } }
        }
    }

    fun toggleReaction(commentId: Long, content: GitHubApi.ReactionContent) {
        val owner = loadedOwner ?: return; val repo = loadedRepo ?: return
        if (commentId in _busyComments.value) return
        loadCommentReactions(commentId)
        _busyComments.update { it + commentId }
        val generation = reads.generation
        viewModelScope.launch {
            try {
                // Ownership must finish before choosing create versus delete.
                reactionJobs[commentId]?.join()
                currentCoroutineContext().ensureActive()
                if (generation != reads.generation) return@launch
                val mine = _viewerReactions.value[commentId]?.get(content.apiValue)
                toggleReactionInternal(owner, repo, commentId, content, mine)
            } finally {
                _busyComments.update { it - commentId }
            }
        }
    }

    /** UI is composed of header + body (markdown) + reactions row + action chip menu. */
    private suspend fun toggleReactionInternal(
        owner: String, repo: String, commentId: Long,
        content: GitHubApi.ReactionContent, mine: Long?,
    ) {
        if (_comments.value.none { it.id == commentId }) return
        val generation = reads.generation
        _busyComments.update { it + commentId }
        try {
            if (mine != null) {
                api.deleteIssueCommentReaction(owner, repo, commentId, mine)
                currentCoroutineContext().ensureActive()
                if (generation != reads.generation) return
                _viewerReactions.update { all -> all[commentId]?.let { m -> all + (commentId to (m - content.apiValue)) } ?: all }
                _comments.update { list -> list.map { if (it.id == commentId) decrement(it, content) else it } }
            } else {
                val created = api.createIssueCommentReaction(owner, repo, commentId, GitHubApi.ReactionRequest(content.apiValue))
                currentCoroutineContext().ensureActive()
                if (generation != reads.generation) return
                _viewerReactions.update { all -> all[commentId]?.let { m -> all + (commentId to (m + (content.apiValue to created.id))) } ?: all + (commentId to mapOf(content.apiValue to created.id)) }
                _comments.update { list -> list.map { if (it.id == commentId) increment(it, content) else it } }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation != reads.generation) return
            issueReporter.reportError("IssueDetail", "toggleReactionInternal", e)
            _actionMessage.value = e.userMessage("Failed to toggle reaction")
        } finally {
            _busyComments.update { it - commentId }
        }
    }

    private fun increment(c: GitHubApi.IssueComment, content: GitHubApi.ReactionContent): GitHubApi.IssueComment {
        val r = (c.reactions ?: com.pockethub.data.model.Reactions())
        val rr = when (content) {
            GitHubApi.ReactionContent.PLUS_ONE -> r.copy(plusOne = r.plusOne + 1)
            GitHubApi.ReactionContent.MINUS_ONE -> r.copy(minusOne = r.minusOne + 1)
            GitHubApi.ReactionContent.LAUGH -> r.copy(laugh = r.laugh + 1)
            GitHubApi.ReactionContent.CONFUSED -> r.copy(confused = r.confused + 1)
            GitHubApi.ReactionContent.HEART -> r.copy(heart = r.heart + 1)
            GitHubApi.ReactionContent.HOORAY -> r.copy(hooray = r.hooray + 1)
            GitHubApi.ReactionContent.ROCKET -> r.copy(rocket = r.rocket + 1)
            GitHubApi.ReactionContent.EYES -> r.copy(eyes = r.eyes + 1)
        }
        return c.copy(reactions = rr)
    }

    private fun decrement(c: GitHubApi.IssueComment, content: GitHubApi.ReactionContent): GitHubApi.IssueComment {
        val r = (c.reactions ?: com.pockethub.data.model.Reactions())
        val rr = when (content) {
            GitHubApi.ReactionContent.PLUS_ONE -> r.copy(plusOne = (r.plusOne - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.MINUS_ONE -> r.copy(minusOne = (r.minusOne - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.LAUGH -> r.copy(laugh = (r.laugh - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.CONFUSED -> r.copy(confused = (r.confused - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.HEART -> r.copy(heart = (r.heart - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.HOORAY -> r.copy(hooray = (r.hooray - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.ROCKET -> r.copy(rocket = (r.rocket - 1).coerceAtLeast(0))
            GitHubApi.ReactionContent.EYES -> r.copy(eyes = (r.eyes - 1).coerceAtLeast(0))
        }
        return c.copy(reactions = rr)
    }

    fun toggleIssueState() {
        val state = _issue.value?.state ?: return
        save(IssueUpdate(state = if (state == "open") "closed" else "open"), if (state == "open") "Issue 已关闭" else "Issue 已重新打开")
    }

    fun saveIssue(title: String, body: String, labels: List<String>, assignees: List<String>, milestone: Int?) {
        // Images dropped by the body edit become unreferenced — clean them up
        // after the update lands (state toggles go through save() with
        // body=null and never touch attachments).
        val removed = com.pockethub.data.remote.AttachmentLifecycle.referencedUrls(_issue.value?.body) -
            com.pockethub.data.remote.AttachmentLifecycle.referencedUrls(body).toSet()
        save(IssueUpdate(title, body, labels, assignees, milestone = milestone), "Issue 已更新",
            afterSuccess = { com.pockethub.data.remote.AttachmentLifecycle.cleanupRemoved(attachmentUploader, removed) })
    }

    private data class IssueUpdate(val title: String? = null, val body: String? = null, val labels: List<String>? = null, val assignees: List<String>? = null, val milestone: Int? = null, val state: String? = null)
    private fun save(change: IssueUpdate, success: String, afterSuccess: suspend () -> Unit = {}) {
        val owner = loadedOwner ?: return; val repo = loadedRepo ?: return; val number = loadedNumber ?: return
        if (_isSaving.value || _isTogglingState.value) return
        viewModelScope.launch {
            if (change.state != null) _isTogglingState.value = true else _isSaving.value = true
            _actionMessage.value = null
            try {
                _issue.value = api.updateIssue(owner, repo, number, GitHubApi.IssueUpdateRequest(change.title, change.body, change.state, change.labels, change.assignees, change.milestone))
                _actionMessage.value = success
                afterSuccess()
            } catch (e: Exception) { _actionMessage.value = e.userMessage("Issue 更新失败") }
            finally { _isSaving.value = false; _isTogglingState.value = false }
        }
    }

    /**
     * Lock or unlock the conversation — mirrors GitHub web's "Lock conversation"
     * affordance (only visible to repo collaborators). When locked the issue can no
     * longer receive comments from non-collaborators. Optimistically flips the local
     * [Issue.locked] flag and rolls back on failure.
     */
    fun toggleLock() {
        val owner = loadedOwner ?: return
        val repo = loadedRepo ?: return
        val number = loadedNumber ?: return
        val current = _issue.value ?: return
        if (_isLocking.value || _isSaving.value || _isTogglingState.value) return
        val willLock = !current.locked
        val before = _issue.value
        _issue.value = current.copy(locked = willLock)
        viewModelScope.launch {
            _isLocking.value = true
            _actionMessage.value = null
            try {
                val resp = if (willLock) api.lockIssue(owner, repo, number) else api.unlockIssue(owner, repo, number)
                if (!resp.isSuccessful) {
                    _issue.value = before
                    _actionMessage.value = "Failed to ${if (willLock) "lock" else "unlock"} (${resp.code()})"
                } else {
                    _actionMessage.value = if (willLock) "Conversation locked" else "Conversation unlocked"
                }
            } catch (e: Exception) {
                issueReporter.reportError("IssueDetail", "toggleLock", e)
                if (e is kotlinx.coroutines.CancellationException) throw e
                _issue.value = before
                _actionMessage.value = e.userMessage("Failed to toggle lock")
            } finally {
                _isLocking.value = false
            }
        }
    }

    fun retry(owner: String, repo: String, number: Int) = loadIssue(owner, repo, number, force = true)
    fun clearActionMessage() { _actionMessage.value = null }
}
