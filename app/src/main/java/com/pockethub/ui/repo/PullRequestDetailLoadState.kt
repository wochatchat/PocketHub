package com.pockethub.ui.repo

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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException

/** Main-thread owner for PR reads; mutations continue to share the same flows. */
internal class PullRequestDetailLoadState(
    private val scope: CoroutineScope,
    private val api: GitHubApi,
    private val reportError: (String, Exception) -> Unit,
) {
    data class Key(val owner: String, val repo: String, val number: Int)
    private data class CommentsResult(
        val items: List<GitHubApi.IssueComment>,
        val page: Int,
        val hasMore: Boolean,
    )

    private class Read(val action: String, val failure: String) {
        val loading = MutableStateFlow(false)
        val error = MutableStateFlow<String?>(null)
        var requested = false
        var loaded = false
        var requestId = 0L
        var job: Job? = null
    }

    private val detailRead = Read("loadPullRequest", "Failed to load PR")
    private val filesRead = Read("loadFiles", "Failed to load files")
    private val reviewsRead = Read("loadReviews", "Failed to load reviews")
    private val reviewCommentsRead = Read("loadReviewComments", "Failed to load review comments")
    private val commentsRead = Read("loadComments", "Failed to load comments")
    private val eventsRead = Read("loadEvents", "Failed to load events")
    private val checksRead = Read("loadChecks", "Failed to load checks")
    private val threadsRead = Read("loadThreads", "Failed to fetch thread status")
    private val reads = listOf(detailRead, filesRead, reviewsRead, reviewCommentsRead,
        commentsRead, eventsRead, checksRead, threadsRead)

    var key: Key? = null
        private set
    var generation = 0L
        private set
    val pr = MutableStateFlow<GitHubApi.PullRequest?>(null)
    val files = MutableStateFlow<List<GitHubApi.PullRequestFile>>(emptyList())
    val reviews = MutableStateFlow<List<GitHubApi.PullRequestReview>>(emptyList())
    val reviewComments = MutableStateFlow<List<GitHubApi.ReviewComment>>(emptyList())
    val comments = MutableStateFlow<List<GitHubApi.IssueComment>>(emptyList())
    val events = MutableStateFlow<List<GitHubApi.IssueEvent>>(emptyList())
    val checkRuns = MutableStateFlow<List<GitHubApi.CheckRun>>(emptyList())
    val threads = MutableStateFlow<Map<Long, ThreadInfo>>(emptyMap())
    val loading = detailRead.loading
    val error = detailRead.error
    val filesLoading = filesRead.loading
    val filesError = filesRead.error
    val reviewsLoading = reviewsRead.loading
    val reviewsError = reviewsRead.error
    val reviewCommentsError = reviewCommentsRead.error
    val commentsLoading = commentsRead.loading
    val commentsError = commentsRead.error
    val hasMoreComments = MutableStateFlow(false)
    val eventsLoading = eventsRead.loading
    val eventsError = eventsRead.error
    val checksLoading = checksRead.loading
    val threadsError = threadsRead.error
    val revision = MutableStateFlow(0L)

    private var commentsPage = 0
    private var retryCommentsWithAppend = false
    private var checksSha: String? = null

    fun load(owner: String, repo: String, number: Int, force: Boolean = false) {
        val nextKey = Key(owner, repo, number)
        if (!force && nextKey == key && (detailRead.loading.value || detailRead.loaded)) return
        val changed = nextKey != key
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
            commentsPage = 0
            hasMoreComments.value = false
            pr.value = null
            files.value = emptyList()
            reviews.value = emptyList()
            reviewComments.value = emptyList()
            comments.value = emptyList()
            events.value = emptyList()
            checkRuns.value = emptyList()
            threads.value = emptyMap()
            checksSha = null
        }
        request(detailRead, fetch = { api.getPullRequest(it.owner, it.repo, it.number) }) {
            pr.value = it
            loadChecks()
        }
        // Refresh only sections the user has already reached, keeping content
        // visible during a same-PR refresh instead of rebuilding the skeleton.
        if (filesRead.requested) loadFiles()
        if (reviewsRead.requested) loadReviews()
        if (reviewCommentsRead.requested) loadReviewComments()
        if (commentsRead.requested) loadComments()
        if (eventsRead.requested) loadEvents()
        if (threadsRead.requested) loadThreads()
    }

    fun loadFiles(force: Boolean = false) = request(filesRead, force,
        { api.getPullRequestFiles(it.owner, it.repo, it.number) },
        { files.value = it.distinctBy { file -> file.filename } })

    fun loadReviews(force: Boolean = false) = request(reviewsRead, force,
        { api.getPullRequestReviews(it.owner, it.repo, it.number) },
        { reviews.value = it.distinctBy { review -> review.id } })

    fun loadReviewComments(force: Boolean = false) = request(reviewCommentsRead, force,
        { api.listPullRequestReviewComments(it.owner, it.repo, it.number) },
        { reviewComments.value = it.distinctBy { comment -> comment.id } })

    fun loadComments(more: Boolean = false, force: Boolean = false): Job? {
        if (commentsRead.loading.value) return commentsRead.job
        if (more && (!commentsRead.loaded || !hasMoreComments.value)) return null
        if (!force && !more && (commentsRead.loaded || commentsRead.error.value != null)) return null
        retryCommentsWithAppend = more
        val firstPage = if (more) commentsPage + 1 else 1
        val lastPage = if (more) firstPage else commentsPage.coerceAtLeast(1)
        val previousIds = if (more) emptySet() else comments.value.mapTo(mutableSetOf()) { it.id }
        return request(commentsRead, force || more, { key ->
            val items = mutableListOf<GitHubApi.IssueComment>()
            var loadedPage = firstPage
            var hasMore = false
            for (page in firstPage..lastPage) {
                val response = api.getIssueComments(key.owner, key.repo, key.number, page = page)
                currentCoroutineContext().ensureActive()
                if (!response.isSuccessful) throw HttpException(response)
                val batch = response.body().orEmpty()
                items += batch
                loadedPage = page
                hasMore = batch.isNotEmpty() && response.headers()["link"].orEmpty().contains("rel=\"next\"")
                if (!hasMore) break
            }
            CommentsResult(items, loadedPage, hasMore)
        }) { result ->
            val retained = if (more) comments.value else comments.value.filter { it.id !in previousIds }
            comments.value = (if (more) retained + result.items else result.items + retained).distinctBy { it.id }
            commentsPage = result.page
            hasMoreComments.value = result.hasMore
        }
    }

    fun retryComments() = loadComments(more = retryCommentsWithAppend, force = true)

    fun loadEvents(force: Boolean = false) = request(eventsRead, force, { key ->
        api.getIssueEvents(key.owner, key.repo, key.number).also {
            if (!it.isSuccessful) throw HttpException(it)
        }
    }, { events.value = it.body().orEmpty().distinctBy { event -> event.id } })

    fun loadChecks(force: Boolean = false): Job? {
        val sha = pr.value?.head?.sha?.takeIf { it.isNotBlank() } ?: return null
        if (sha != checksSha) {
            checksRead.job?.cancel()
            checksRead.job = null
            checksRead.loading.value = false
            checksRead.loaded = false
            checksRead.error.value = null
            checksRead.requestId++
            checksSha = sha
            checkRuns.value = emptyList()
        }
        return request(checksRead, force, { api.listCheckRuns(it.owner, it.repo, sha) },
            { checkRuns.value = it.runs })
    }

    fun loadThreads(force: Boolean = false) = request(threadsRead, force, { key ->
        val response = api.graphQL(GitHubApi.GraphQLRequest(
            query = REVIEW_THREADS_QUERY,
            variables = mapOf("owner" to JsonPrimitive(key.owner), "repo" to JsonPrimitive(key.repo),
                "number" to JsonPrimitive(key.number)),
        ))
        response.errors?.firstOrNull()?.let { throw IllegalStateException(it.message) }
        val data = response.data ?: throw IllegalStateException("Empty GraphQL response")
        val nodes = data["repository"]?.jsonObject?.get("pullRequest")?.jsonObject
            ?.get("reviewThreads")?.jsonObject?.get("nodes")?.jsonArray
            ?: throw IllegalStateException("Missing review threads")
        buildMap {
            for (node in nodes) {
                val thread = node.jsonObject
                val id = thread["id"]?.jsonPrimitive?.content ?: continue
                val resolved = thread["isResolved"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: continue
                val root = thread["comments"]?.jsonObject?.get("nodes")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("databaseId")?.jsonPrimitive?.content?.toLongOrNull() ?: continue
                put(root, ThreadInfo(id, resolved))
            }
        }
    }, { threads.value = it })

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
