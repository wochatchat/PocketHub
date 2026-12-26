package com.pockethub.ui.repo

import com.pockethub.data.model.Issue
import com.pockethub.data.model.User
import com.pockethub.data.remote.GitHubApi
import com.pockethub.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** Owns read requests on the main thread; mutations keep using the same flows. */
internal class IssueDetailLoadState(
    private val scope: CoroutineScope,
    private val api: GitHubApi,
    private val reportError: (String, Exception) -> Unit,
) {
    data class Key(val owner: String, val repo: String, val number: Int)

    var key: Key? = null
        private set
    var generation = 0L
        private set
    val issue = MutableStateFlow<Issue?>(null)
    val comments = MutableStateFlow<List<GitHubApi.IssueComment>>(emptyList())
    val events = MutableStateFlow<List<GitHubApi.IssueEvent>>(emptyList())
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val commentsLoading = MutableStateFlow(false)
    val loadingMoreComments = MutableStateFlow(false)
    val hasMoreComments = MutableStateFlow(false)
    val commentsError = MutableStateFlow<String?>(null)
    val eventsError = MutableStateFlow<String?>(null)
    val labels = MutableStateFlow<List<Issue.Label>>(emptyList())
    val milestones = MutableStateFlow<List<Issue.Milestone>>(emptyList())
    val assignees = MutableStateFlow<List<User>>(emptyList())
    val metadataLoading = MutableStateFlow(false)
    val metadataError = MutableStateFlow<String?>(null)

    private var issueJob: Job? = null
    private var commentsJob: Job? = null
    private var eventsJob: Job? = null
    private var commentsPage = 0
    private var commentsRequest = 0L
    private var eventsRequest = 0L
    private var metadataJob: Job? = null
    private var metadataKey: Pair<String, String>? = null
    private var metadataRequest = 0L
    private val loadedMetadata = mutableSetOf<String>()

    fun load(owner: String, repo: String, number: Int, force: Boolean = false) {
        val nextKey = Key(owner, repo, number)
        if (!force && nextKey == key && (loading.value || issue.value != null)) return
        val version = ++generation
        issueJob?.cancel()
        commentsJob?.cancel()
        eventsJob?.cancel()
        commentsRequest++
        eventsRequest++
        commentsLoading.value = false
        loadingMoreComments.value = false
        if (nextKey != key) {
            issue.value = null
            comments.value = emptyList()
            events.value = emptyList()
            commentsPage = 0
            hasMoreComments.value = false
            commentsError.value = null
            eventsError.value = null
        }
        val repoKey = owner to repo
        if (metadataKey != repoKey) {
            metadataRequest++
            metadataJob?.cancel()
            metadataKey = repoKey
            loadedMetadata.clear()
            labels.value = emptyList()
            milestones.value = emptyList()
            assignees.value = emptyList()
            metadataLoading.value = false
            metadataError.value = null
        }
        key = nextKey
        loading.value = true
        error.value = null
        issueJob = scope.launch {
            try {
                val result = api.getIssue(owner, repo, number)
                currentCoroutineContext().ensureActive()
                if (generation == version) issue.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == version) {
                    reportError("loadIssue", e)
                    error.value = e.userMessage("Failed to load issue")
                }
            } finally {
                if (generation == version) loading.value = false
            }
        }
        loadComments(firstPage = true)
        loadEvents()
    }

    fun loadComments(firstPage: Boolean) {
        val requestKey = key ?: return
        if (commentsLoading.value || (!firstPage && !hasMoreComments.value)) return
        val request = ++commentsRequest
        val page = if (firstPage) 1 else commentsPage + 1
        commentsLoading.value = true
        loadingMoreComments.value = !firstPage
        commentsError.value = null
        if (firstPage) {
            comments.value = emptyList()
            commentsPage = 0
            hasMoreComments.value = false
        }
        commentsJob = scope.launch {
            try {
                val response = api.getIssueComments(requestKey.owner, requestKey.repo, requestKey.number, page = page)
                currentCoroutineContext().ensureActive()
                if (request != commentsRequest) return@launch
                if (!response.isSuccessful) throw HttpException(response)
                val items = response.body().orEmpty()
                // Preserve comments posted while page one was in flight and
                // overlap between server pages after insertions or deletions.
                comments.value = (if (firstPage) items + comments.value else comments.value + items).distinctBy { it.id }
                commentsPage = page
                hasMoreComments.value = items.isNotEmpty() && response.headers()["link"].orEmpty().contains("rel=\"next\"")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == commentsRequest) {
                    reportError("loadComments", e)
                    commentsError.value = e.userMessage("Failed to load comments")
                }
            } finally {
                if (request == commentsRequest) {
                    commentsLoading.value = false
                    loadingMoreComments.value = false
                }
            }
        }
    }

    fun retryComments() = loadComments(firstPage = commentsPage == 0)

    fun loadEvents() {
        val requestKey = key ?: return
        val request = ++eventsRequest
        eventsJob?.cancel()
        eventsError.value = null
        eventsJob = scope.launch {
            try {
                val response = api.getIssueEvents(requestKey.owner, requestKey.repo, requestKey.number)
                currentCoroutineContext().ensureActive()
                if (request != eventsRequest) return@launch
                if (!response.isSuccessful) throw HttpException(response)
                events.value = response.body().orEmpty().distinctBy { it.id }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == eventsRequest) {
                    reportError("loadTimelineEvents", e)
                    eventsError.value = e.userMessage("Failed to load events")
                }
            }
        }
    }

    /** Called when the editor opens; successful empty responses are cached too. */
    fun loadMetadata(owner: String, repo: String) {
        val repoKey = owner to repo
        if (metadataKey != repoKey || metadataLoading.value || loadedMetadata.size == 3) return
        val request = ++metadataRequest
        metadataLoading.value = true
        metadataError.value = null
        metadataJob = scope.launch {
            try {
                coroutineScope {
                    suspend fun <T> fetch(name: String, target: MutableStateFlow<List<T>>, block: suspend () -> List<T>) {
                        if (name in loadedMetadata) return
                        try {
                            val result = block()
                            currentCoroutineContext().ensureActive()
                            if (request == metadataRequest) {
                                target.value = result
                                loadedMetadata += name
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (request == metadataRequest) {
                                reportError("loadMetadata:$name", e)
                                metadataError.value = e.userMessage("Failed to load issue metadata")
                            }
                        }
                    }
                    launch { fetch("labels", labels) { api.getRepositoryLabels(owner, repo) } }
                    launch { fetch("milestones", milestones) { api.getRepositoryMilestones(owner, repo) } }
                    launch { fetch("assignees", assignees) { api.getRepositoryAssignees(owner, repo) } }
                }
            } finally {
                if (request == metadataRequest) metadataLoading.value = false
            }
        }
    }
}
