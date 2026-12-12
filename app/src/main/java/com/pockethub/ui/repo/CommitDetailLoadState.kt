package com.pockethub.ui.repo

import com.pockethub.data.model.Repository
import com.pockethub.data.remote.GitHubApi
import com.pockethub.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** Main-thread owner for commit reads; comment mutations share the same flow. */
internal class CommitDetailLoadState(
    private val scope: CoroutineScope,
    private val api: GitHubApi,
    private val reportError: (String, Exception) -> Unit,
) {
    data class Key(val owner: String, val repo: String, val sha: String)

    private class Read(val action: String, val failure: String) {
        val loading = MutableStateFlow(false)
        val error = MutableStateFlow<String?>(null)
        var requested = false
        var loaded = false
        var requestId = 0L
        var job: Job? = null
    }

    private val detailRead = Read("load", "Failed to load commit")
    private val repoRead = Read("loadRepository", "Failed to load repository")
    private val commentsRead = Read("loadComments", "Failed to load commit comments")
    private val reads = listOf(detailRead, repoRead, commentsRead)
    var key: Key? = null
        private set
    var generation = 0L
        private set
    val revision = MutableStateFlow(0L)
    val commit = MutableStateFlow<GitHubApi.CommitDetail?>(null)
    val repoInfo = MutableStateFlow<Repository?>(null)
    val comments = MutableStateFlow<List<GitHubApi.CommitComment>>(emptyList())
    val loading = detailRead.loading
    val error = detailRead.error
    val commentsLoading = commentsRead.loading
    val commentsError = commentsRead.error
    val hasMoreComments = MutableStateFlow(false)
    private var commentsPage = 0
    private var retryCommentsWithAppend = false
    private val postedComments = linkedMapOf<Long, GitHubApi.CommitComment>()

    fun load(owner: String, repo: String, sha: String, force: Boolean = false) {
        val nextKey = Key(owner, repo, sha)
        if (!force && nextKey == key && (detailRead.loading.value || detailRead.loaded)) return
        val changed = nextKey != key
        val repoChanged = key?.owner != owner || key?.repo != repo
        generation++
        reads.forEach { read ->
            read.job?.cancel()
            read.job = null
            read.loading.value = false
            read.error.value = null
            read.loaded = false
            if (changed) read.requested = false
        }
        key = nextKey
        revision.value = generation
        if (changed) {
            commit.value = null
            comments.value = emptyList()
            commentsPage = 0
            hasMoreComments.value = false
            retryCommentsWithAppend = false
            postedComments.clear()
        }
        // Permission/default-branch data can be reused between commits in one repo.
        if (repoChanged) repoInfo.value = null
        repoRead.loaded = !force && repoInfo.value != null
        request(detailRead, fetch = { api.getCommit(it.owner, it.repo, it.sha) }) {
            commit.value = it
        }
        request(repoRead, fetch = { api.getRepository(it.owner, it.repo) }) {
            repoInfo.value = it
        }
        if (commentsRead.requested) loadComments()
    }

    fun loadComments(more: Boolean = false, force: Boolean = false): Job? {
        if (commentsRead.loading.value) return commentsRead.job
        if (more && (!commentsRead.loaded || !hasMoreComments.value)) return null
        if (!force && !more && (commentsRead.loaded || commentsRead.error.value != null)) return null
        retryCommentsWithAppend = more
        val firstPage = if (more) commentsPage + 1 else 1
        val lastPage = if (more) firstPage else commentsPage.coerceAtLeast(1)
        val previousIds = if (more) emptySet() else comments.value.mapTo(mutableSetOf()) { it.id }
        return request(commentsRead, force || more, { key ->
            val items = mutableListOf<GitHubApi.CommitComment>()
            var loadedPage = firstPage
            var hasMore = false
            for (page in firstPage..lastPage) {
                val response = api.getCommitCommentsPage(key.owner, key.repo, key.sha, page = page)
                currentCoroutineContext().ensureActive()
                if (!response.isSuccessful) throw HttpException(response)
                val batch = response.body().orEmpty()
                items += batch
                loadedPage = page
                hasMore = batch.isNotEmpty() && response.headers()["link"].orEmpty().contains("rel=\"next\"")
                if (!hasMore) break
            }
            Triple(items, loadedPage, hasMore)
        }) { (items, page, hasMore) ->
            // Preserve comments created during a read; deduplicate overlapping pages.
            val retained = comments.value.filter { it.id !in postedComments && (more || it.id !in previousIds) }
            items.forEach { postedComments.remove(it.id) }
            comments.value = ((if (more) retained + items else items + retained) + postedComments.values)
                .distinctBy { it.id }
            commentsPage = page
            hasMoreComments.value = hasMore
        }
    }

    fun retryComments() = loadComments(more = retryCommentsWithAppend, force = true)

    fun addComment(requestKey: Key, comment: GitHubApi.CommitComment) {
        if (key != requestKey) return
        postedComments[comment.id] = comment
        comments.value = (comments.value + comment).distinctBy { it.id }
    }

    private fun <T> request(
        read: Read,
        force: Boolean = false,
        fetch: suspend (Key) -> T,
        publish: (T) -> Unit,
    ): Job? {
        val requestKey = key ?: return null
        if (read.loading.value) return read.job
        if (!force && (read.loaded || read.error.value != null)) return null
        val version = generation
        val request = ++read.requestId
        read.requested = true
        read.loading.value = true
        read.error.value = null
        val job = scope.launch(start = CoroutineStart.LAZY) {
            fun isCurrent() = version == generation && requestKey == key && request == read.requestId
            try {
                val result = fetch(requestKey)
                currentCoroutineContext().ensureActive()
                if (isCurrent()) {
                    publish(result)
                    read.loaded = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isCurrent()) {
                    reportError(read.action, e)
                    read.error.value = e.userMessage(read.failure)
                }
            } finally {
                if (isCurrent()) {
                    read.loading.value = false
                    read.job = null
                }
            }
        }
        read.job = job
        job.start()
        return job
    }
}
