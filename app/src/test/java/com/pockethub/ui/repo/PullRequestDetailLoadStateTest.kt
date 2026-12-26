package com.pockethub.ui.repo

import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Headers
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

@OptIn(ExperimentalCoroutinesApi::class)
class PullRequestDetailLoadStateTest {
    private fun api(handler: suspend (String, Array<out Any?>) -> Any): GitHubApi =
        Proxy.newProxyInstance(GitHubApi::class.java.classLoader, arrayOf(GitHubApi::class.java)) { _, method, args ->
            val params = requireNotNull(args)
            val request: suspend () -> Any = { handler(method.name, params) }
            @Suppress("UNCHECKED_CAST")
            request.startCoroutineUninterceptedOrReturn(params.last() as Continuation<Any>)
        } as GitHubApi

    private fun defaultResponse(name: String, params: Array<out Any?>): Any = when (name) {
        "getPullRequest" -> GitHubApi.PullRequest(number = params[2] as Int, title = "${params[0]}/${params[1]}",
            head = GitHubApi.PullRequest.RefInfo(sha = "${params[1]}-head"))
        "getPullRequestFiles" -> emptyList<GitHubApi.PullRequestFile>()
        "getPullRequestReviews" -> emptyList<GitHubApi.PullRequestReview>()
        "listPullRequestReviewComments" -> emptyList<GitHubApi.ReviewComment>()
        "getIssueComments" -> Response.success(emptyList<GitHubApi.IssueComment>())
        "getIssueEvents" -> Response.success(emptyList<GitHubApi.IssueEvent>())
        "listCheckRuns" -> GitHubApi.CheckRunsResponse()
        "graphQL" -> GitHubApi.GraphQLResponse(data = buildJsonObject {
            put("repository", buildJsonObject {
                put("pullRequest", buildJsonObject {
                    put("reviewThreads", buildJsonObject { put("nodes", buildJsonArray {}) })
                })
            })
        })
        else -> error("Unexpected API call: $name")
    }

    private fun TestScope.state(handler: suspend (String, Array<out Any?>) -> Any = ::defaultResponse) =
        PullRequestDetailLoadState(backgroundScope, api(handler)) { _, _ -> }

    @Test
    fun `duplicate entry shares detail request and defers heavy sections`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val state = state { name, params ->
            calls += name
            if (name == "getPullRequest") pending.await()
            defaultResponse(name, params)
        }
        state.load("owner", "repo", 7)
        state.load("owner", "repo", 7)
        runCurrent()
        assertEquals(1, calls.count { it == "getPullRequest" })
        assertFalse(calls.any { it in setOf("getPullRequestFiles", "getPullRequestReviews", "getIssueComments", "getIssueEvents") })
        pending.complete(Unit)
        runCurrent()
        assertEquals("owner/repo", state.pr.value?.title)
        assertEquals(1, calls.count { it == "listCheckRuns" })
    }

    @Test
    fun `reached sections load once and preserve page order`() = runTest {
        val calls = mutableListOf<String>()
        val state = state { name, params ->
            calls += name
            defaultResponse(name, params)
        }
        state.load("owner", "repo", 3)
        runCurrent()
        state.loadFiles(); state.loadFiles()
        state.loadReviewComments(); state.loadReviewComments()
        state.loadThreads(); state.loadThreads()
        state.loadReviews(); state.loadReviews()
        state.loadComments(); state.loadComments()
        state.loadEvents(); state.loadEvents()
        runCurrent()
        assertEquals(1, calls.count { it == "getPullRequestFiles" })
        assertEquals(1, calls.count { it == "listPullRequestReviewComments" })
        assertEquals(1, calls.count { it == "graphQL" })
        assertEquals(1, calls.count { it == "getPullRequestReviews" })
        assertEquals(1, calls.count { it == "getIssueComments" })
        assertEquals(1, calls.count { it == "getIssueEvents" })
    }

    @Test
    fun `same number in another repo ignores late response`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val state = state { name, params ->
            val repo = params[1] as String
            if (name == "getPullRequest" && repo == "old") {
                withContext(NonCancellable) { pending.await() }
                GitHubApi.PullRequest(number = 9, title = "late old")
            } else defaultResponse(name, params)
        }
        state.load("owner", "old", 9)
        runCurrent()
        state.load("owner", "new", 9)
        runCurrent()
        assertEquals("owner/new", state.pr.value?.title)
        pending.complete(Unit)
        runCurrent()
        assertEquals("owner/new", state.pr.value?.title)
        assertEquals("new-head", state.pr.value?.head?.sha)
        assertFalse(state.loading.value)
        assertNull(state.error.value)
    }

    @Test
    fun `failed section retry succeeds without duplicating other loaded content`() = runTest {
        var fileCalls = 0
        val state = state { name, params ->
            if (name == "getPullRequestFiles" && ++fileCalls == 1) throw IOException("offline")
            defaultResponse(name, params)
        }
        state.load("owner", "repo", 4)
        runCurrent()
        state.loadFiles()
        runCurrent()
        assertNotNull(state.filesError.value)
        state.loadFiles(force = true)
        runCurrent()
        assertEquals(2, fileCalls)
        assertNull(state.filesError.value)
        assertEquals(emptyList<GitHubApi.PullRequestFile>(), state.files.value)
    }

    @Test
    fun `switching repository cancels all section reads and ignores their late results`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val state = state { name, params ->
            if (name != "graphQL" && params[1] == "old" && name != "getPullRequest") {
                withContext(NonCancellable) { pending.await() }
            }
            when (name) {
                "getPullRequestFiles" -> listOf(GitHubApi.PullRequestFile(filename = params[1] as String))
                "getPullRequestReviews" -> listOf(GitHubApi.PullRequestReview(id = if (params[1] == "old") 1 else 2))
                "getIssueComments" -> Response.success(listOf(GitHubApi.IssueComment(id = if (params[1] == "old") 1 else 2)))
                "getIssueEvents" -> Response.success(listOf(GitHubApi.IssueEvent(id = if (params[1] == "old") 1 else 2)))
                "listCheckRuns" -> GitHubApi.CheckRunsResponse(runs = listOf(GitHubApi.CheckRun(name = params[1] as String)))
                else -> defaultResponse(name, params)
            }
        }
        state.load("owner", "old", 1)
        state.loadFiles(); state.loadReviews(); state.loadComments(); state.loadEvents()
        runCurrent()
        state.load("owner", "new", 1)
        state.loadFiles(); state.loadReviews(); state.loadComments(); state.loadEvents()
        runCurrent()
        pending.complete(Unit)
        runCurrent()
        assertEquals("new", state.files.value.single().filename)
        assertEquals(2L, state.reviews.value.single().id)
        assertEquals(2L, state.comments.value.single().id)
        assertEquals(2L, state.events.value.single().id)
        assertEquals("new", state.checkRuns.value.single().name)
        assertFalse(state.loading.value)
        assertFalse(state.commentsLoading.value)
    }

    @Test
    fun `forced refresh keeps content visible and only reloads reached sections`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        var refresh = false
        val state = state { name, params ->
            calls += name
            if (refresh) pending.await()
            if (name == "getPullRequestFiles") listOf(GitHubApi.PullRequestFile(filename = "file.kt"))
            else defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        state.loadFiles()
        runCurrent()
        refresh = true
        state.load("owner", "repo", 1, force = true)
        runCurrent()
        assertEquals("owner/repo", state.pr.value?.title)
        assertEquals("file.kt", state.files.value.single().filename)
        assertTrue(state.loading.value)
        assertEquals(2, calls.count { it == "getPullRequest" })
        assertEquals(2, calls.count { it == "getPullRequestFiles" })
        assertFalse(calls.contains("getIssueComments"))
        assertFalse(calls.contains("getPullRequestReviews"))
        pending.complete(Unit)
        runCurrent()
        assertFalse(state.loading.value)
        assertNull(state.error.value)
    }

    @Test
    fun `same PR refresh ignores late section response from previous generation`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var fileCalls = 0
        val state = state { name, params ->
            if (name == "getPullRequestFiles") {
                val call = ++fileCalls
                if (call == 1) withContext(NonCancellable) { pending.await() }
                listOf(GitHubApi.PullRequestFile(filename = "file-$call.kt"))
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 8)
        state.loadFiles()
        runCurrent()
        state.load("owner", "repo", 8, force = true)
        runCurrent()
        assertEquals("file-2.kt", state.files.value.single().filename)
        pending.complete(Unit)
        runCurrent()
        assertEquals(2, fileCalls)
        assertEquals("file-2.kt", state.files.value.single().filename)
        assertFalse(state.filesLoading.value)
        assertNull(state.filesError.value)
    }

    @Test
    fun `changed head SHA ignores old checks and deduplicates refresh`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val shas = mutableListOf<String>()
        val state = state { name, params ->
            if (name == "listCheckRuns") {
                val sha = params[2] as String
                shas += sha
                if (sha == "repo-head") withContext(NonCancellable) { pending.await() }
                GitHubApi.CheckRunsResponse(runs = listOf(GitHubApi.CheckRun(name = sha)))
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 8)
        runCurrent()
        state.pr.value = state.pr.value?.copy(head = GitHubApi.PullRequest.RefInfo(sha = "updated-head"))
        state.loadChecks()
        state.loadChecks(force = true)
        runCurrent()
        assertEquals("updated-head", state.checkRuns.value.single().name)
        pending.complete(Unit)
        runCurrent()
        assertEquals(listOf("repo-head", "updated-head"), shas)
        assertEquals("updated-head", state.checkRuns.value.single().name)
        assertFalse(state.checksLoading.value)
    }

    @Test
    fun `failed thread query exposes error and can be retried`() = runTest {
        var threadCalls = 0
        val state = state { name, params ->
            if (name == "graphQL" && ++threadCalls == 1) {
                GitHubApi.GraphQLResponse(data = null)
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 8)
        runCurrent()
        state.loadThreads()
        runCurrent()
        assertNotNull(state.threadsError.value)
        state.loadThreads()
        runCurrent()
        assertEquals(1, threadCalls)
        state.loadThreads(force = true)
        runCurrent()
        assertEquals(2, threadCalls)
        assertNull(state.threadsError.value)
        assertTrue(state.threads.value.isEmpty())
    }

    @Test
    fun `comments pagination retries failed page and deduplicates overlap`() = runTest {
        val pages = mutableListOf<Int>()
        var failSecond = true
        fun page(vararg ids: Long, next: Boolean = false): Response<List<GitHubApi.IssueComment>> =
            Response.success(ids.map { GitHubApi.IssueComment(id = it, body = "comment-$it") },
                if (next) Headers.headersOf("link", "<https://api.github.com/comments?page=2>; rel=\"next\"") else Headers.headersOf())
        val state = state { name, params ->
            if (name == "getIssueComments") {
                val requestedPage = params[4] as Int
                pages += requestedPage
                when (requestedPage) {
                    1 -> page(1, 2, next = true)
                    2 -> if (failSecond) { failSecond = false; Response.error<List<GitHubApi.IssueComment>>(500, "offline".toResponseBody()) } else page(2, 3)
                    else -> error("Unexpected page $requestedPage")
                }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 5)
        runCurrent()
        state.loadComments()
        runCurrent()
        assertTrue(state.hasMoreComments.value)
        state.loadComments(more = true)
        runCurrent()
        assertNotNull(state.commentsError.value)
        state.retryComments()
        runCurrent()
        assertEquals(listOf(1, 2, 2), pages)
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })
        assertNull(state.commentsError.value)
    }

    @Test
    fun `failed multi-page refresh retains comments and retry restarts at first page`() = runTest {
        val pages = mutableListOf<Int>()
        var failRefreshSecondPage = false
        fun page(vararg ids: Long, next: Boolean = false): Response<List<GitHubApi.IssueComment>> =
            Response.success(ids.map { GitHubApi.IssueComment(id = it) },
                if (next) Headers.headersOf("link", "<https://api.github.com/comments?page=2>; rel=\"next\"") else Headers.headersOf())
        val state = state { name, params ->
            if (name == "getIssueComments") {
                val requestedPage = params[4] as Int
                pages += requestedPage
                if (failRefreshSecondPage && requestedPage == 2) {
                    failRefreshSecondPage = false
                    Response.error<List<GitHubApi.IssueComment>>(500, "offline".toResponseBody())
                } else when (requestedPage) {
                    1 -> page(1, 2, next = true)
                    2 -> page(2, 3)
                    else -> error("Unexpected page $requestedPage")
                }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 6)
        runCurrent()
        state.loadComments()
        runCurrent()
        state.loadComments(more = true)
        runCurrent()
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })

        failRefreshSecondPage = true
        state.load("owner", "repo", 6, force = true)
        runCurrent()
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })
        assertNotNull(state.commentsError.value)

        state.retryComments()
        runCurrent()
        assertEquals(listOf(1, 2, 1, 2, 1, 2), pages)
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })
        assertNull(state.commentsError.value)
    }
}
