package com.pockethub.ui.repo

import com.pockethub.data.model.Issue
import com.pockethub.data.model.User
import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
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
class IssueDetailLoadStateTest {
    private fun api(handler: suspend (String, Array<out Any?>) -> Any): GitHubApi =
        Proxy.newProxyInstance(GitHubApi::class.java.classLoader, arrayOf(GitHubApi::class.java)) { _, method, args ->
            val params = requireNotNull(args)
            val request: suspend () -> Any = { handler(method.name, params) }
            @Suppress("UNCHECKED_CAST")
            request.startCoroutineUninterceptedOrReturn(params.last() as Continuation<Any>)
        } as GitHubApi

    private fun defaultResponse(name: String, params: Array<out Any?>): Any = when (name) {
        "getIssue" -> Issue(id = 1, number = params[2] as Int, title = "${params[0]}/${params[1]}")
        "getIssueComments" -> page()
        "getIssueEvents" -> Response.success(emptyList<GitHubApi.IssueEvent>())
        "getRepositoryLabels" -> emptyList<Issue.Label>()
        "getRepositoryMilestones" -> emptyList<Issue.Milestone>()
        "getRepositoryAssignees" -> emptyList<User>()
        else -> error("Unexpected API call: $name")
    }

    private fun page(vararg ids: Long, next: Boolean = false): Response<List<GitHubApi.IssueComment>> =
        Response.success(ids.map { GitHubApi.IssueComment(id = it, body = "comment-$it") },
            if (next) Headers.headersOf("link", "<https://api.github.com/comments?page=2>; rel=\"next\"")
            else Headers.headersOf())

    private fun TestScope.state(handler: suspend (String, Array<out Any?>) -> Any = ::defaultResponse) =
        IssueDetailLoadState(backgroundScope, api(handler)) { _, _ -> }

    @Test
    fun `duplicate issue loads share all requests and do not load editor metadata`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val state = state { name, params ->
            calls += name
            if (name == "getIssue") pending.await()
            defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        state.load("owner", "repo", 1)
        assertTrue(state.loading.value)
        runCurrent()
        assertEquals(listOf("getIssue", "getIssueComments", "getIssueEvents"), calls)
        pending.complete(Unit)
        runCurrent()
        state.load("owner", "repo", 1)
        runCurrent()
        assertEquals(3, calls.size)
        assertFalse(state.loading.value)
    }

    @Test
    fun `same issue number in another repository cancels and ignores every late response`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var cancelled = 0
        val state = state { name, params ->
            val repo = params[1] as String
            if (repo == "old") {
                try { awaitCancellation() } finally {
                    cancelled++
                    withContext(NonCancellable) { pending.await() }
                }
            }
            when (name) {
                "getIssueComments" -> page(if (repo == "old") 1 else 2)
                "getIssueEvents" -> Response.success(listOf(GitHubApi.IssueEvent(id = if (repo == "old") 1 else 2)))
                else -> defaultResponse(name, params)
            }
        }
        state.load("owner", "old", 1)
        runCurrent()
        state.load("owner", "new", 1)
        runCurrent()
        assertEquals(3, cancelled)
        assertEquals("owner/new", state.issue.value?.title)
        assertEquals(listOf(2L), state.comments.value.map { it.id })
        pending.complete(Unit)
        runCurrent()
        assertEquals("owner/new", state.issue.value?.title)
        assertEquals(listOf(2L), state.events.value.map { it.id })
        assertEquals(listOf(2L), state.comments.value.map { it.id })
        assertFalse(state.loading.value)
        assertNull(state.error.value)
    }

    @Test
    fun `load more cannot race the first page or another append and overlaps are deduplicated`() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val pages = mutableListOf<Int>()
        val state = state { name, params ->
            if (name == "getIssueComments") {
                val requestedPage = params[4] as Int
                pages += requestedPage
                if (requestedPage == 1) { first.await(); page(1, 2, next = true) }
                else { second.await(); page(2, 3) }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        state.loadComments(firstPage = false)
        runCurrent()
        assertEquals(listOf(1), pages)
        first.complete(Unit)
        runCurrent()
        state.loadComments(firstPage = false)
        state.loadComments(firstPage = false)
        assertTrue(state.loadingMoreComments.value)
        runCurrent()
        assertEquals(listOf(1, 2), pages)
        second.complete(Unit)
        runCurrent()
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })
        assertFalse(state.hasMoreComments.value)
        state.loadComments(firstPage = false)
        runCurrent()
        assertEquals(2, pages.size)
    }

    @Test
    fun `failed append keeps comments and retries the same page`() = runTest {
        val pages = mutableListOf<Int>()
        var fail = true
        val state = state { name, params ->
            if (name == "getIssueComments") {
                val requestedPage = params[4] as Int
                pages += requestedPage
                when {
                    requestedPage == 1 -> page(1, next = true)
                    fail -> { fail = false; throw IOException("offline") }
                    else -> page(1, 2)
                }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        runCurrent()
        state.loadComments(firstPage = false)
        runCurrent()
        assertEquals(listOf(1L), state.comments.value.map { it.id })
        assertNotNull(state.commentsError.value)
        assertFalse(state.commentsLoading.value)
        state.retryComments()
        runCurrent()
        assertEquals(listOf(1, 2, 2), pages)
        assertEquals(listOf(1L, 2L), state.comments.value.map { it.id })
        assertNull(state.commentsError.value)
    }

    @Test
    fun `HTTP failures stay visible and first page retry recovers`() = runTest {
        var fail = true
        val state = state { name, params ->
            when (name) {
                "getIssueComments" -> if (fail) Response.error<List<GitHubApi.IssueComment>>(403, "denied".toResponseBody()) else page(1)
                "getIssueEvents" -> Response.error<List<GitHubApi.IssueEvent>>(500, "server".toResponseBody())
                else -> defaultResponse(name, params)
            }
        }
        state.load("owner", "repo", 1)
        runCurrent()
        assertNotNull(state.commentsError.value)
        assertNotNull(state.eventsError.value)
        assertFalse(state.commentsLoading.value)
        assertFalse(state.hasMoreComments.value)
        fail = false
        state.retryComments()
        runCurrent()
        assertEquals(listOf(1L), state.comments.value.map { it.id })
        assertNull(state.commentsError.value)
    }

    @Test
    fun `comments posted while page one loads are preserved without duplicate ids`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val state = state { name, params ->
            if (name == "getIssueComments") { pending.await(); page(1, 2) }
            else defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        runCurrent()
        state.comments.value = listOf(GitHubApi.IssueComment(id = 2), GitHubApi.IssueComment(id = 3))
        pending.complete(Unit)
        runCurrent()
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })
    }

    @Test
    fun `editor requests run once including empty results and retry only failed sections`() = runTest {
        val counts = mutableMapOf<String, Int>()
        var failAssignees = true
        val state = state { name, params ->
            counts[name] = counts.getOrDefault(name, 0) + 1
            if (name == "getRepositoryAssignees" && failAssignees) {
                failAssignees = false
                throw IOException("offline")
            }
            defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        runCurrent()
        assertNull(counts["getRepositoryLabels"])
        state.loadMetadata("owner", "repo")
        state.loadMetadata("owner", "repo")
        runCurrent()
        assertNotNull(state.metadataError.value)
        assertFalse(state.metadataLoading.value)
        state.loadMetadata("owner", "repo")
        runCurrent()
        assertNull(state.metadataError.value)
        state.loadMetadata("owner", "repo")
        runCurrent()
        assertEquals(1, counts["getRepositoryLabels"])
        assertEquals(1, counts["getRepositoryMilestones"])
        assertEquals(2, counts["getRepositoryAssignees"])
    }

    @Test
    fun `repository switch prevents late metadata from populating the new editor`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val state = state { name, params ->
            if (name.startsWith("getRepository") && params[1] == "old") {
                withContext(NonCancellable) { pending.await() }
            }
            if (name == "getRepositoryLabels") listOf(Issue.Label(name = params[1] as String))
            else defaultResponse(name, params)
        }
        state.load("owner", "old", 1)
        state.loadMetadata("owner", "old")
        runCurrent()
        state.load("owner", "new", 1)
        state.loadMetadata("owner", "new")
        runCurrent()
        assertEquals("new", state.labels.value.single().name)
        pending.complete(Unit)
        runCurrent()
        assertEquals("new", state.labels.value.single().name)
        assertFalse(state.metadataLoading.value)
        assertNull(state.metadataError.value)
    }

    @Test
    fun `forced refresh ignores late results for the same issue`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var issueCalls = 0
        val state = state { name, params ->
            if (name == "getIssue") {
                if (++issueCalls == 1) {
                    withContext(NonCancellable) { pending.await() }
                    Issue(id = 1, number = 1, title = "old")
                } else Issue(id = 1, number = 1, title = "new")
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", 1)
        runCurrent()
        state.load("owner", "repo", 1, force = true)
        runCurrent()
        assertEquals("new", state.issue.value?.title)
        pending.complete(Unit)
        runCurrent()
        assertEquals("new", state.issue.value?.title)
        assertFalse(state.loading.value)
    }
}
