package com.pockethub.ui.repo

import com.pockethub.data.model.Repository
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
class CommitDetailLoadStateTest {
    private fun api(handler: suspend (String, Array<out Any?>) -> Any): GitHubApi =
        Proxy.newProxyInstance(GitHubApi::class.java.classLoader, arrayOf(GitHubApi::class.java)) { _, method, args ->
            val params = requireNotNull(args)
            val request: suspend () -> Any = { handler(method.name, params) }
            @Suppress("UNCHECKED_CAST")
            request.startCoroutineUninterceptedOrReturn(params.last() as Continuation<Any>)
        } as GitHubApi

    private fun defaultResponse(name: String, params: Array<out Any?>): Any = when (name) {
        "getCommit" -> GitHubApi.CommitDetail(sha = params[2] as String, htmlUrl = "${params[0]}/${params[1]}")
        "getRepository" -> Repository(id = 1, name = params[1] as String,
            fullName = "${params[0]}/${params[1]}", owner = User(login = params[0] as String))
        "getCommitCommentsPage" -> page()
        else -> error("Unexpected API call: $name")
    }

    private fun page(vararg ids: Long, next: Boolean = false): Response<List<GitHubApi.CommitComment>> =
        Response.success(ids.map { GitHubApi.CommitComment(id = it, body = "comment-$it") },
            if (next) Headers.headersOf("link", "<https://api.github.com/comments?page=2>; rel=\"next\"")
            else Headers.headersOf())

    private fun TestScope.state(handler: suspend (String, Array<out Any?>) -> Any = ::defaultResponse) =
        CommitDetailLoadState(backgroundScope, api(handler)) { _, _ -> }

    @Test
    fun `duplicate loads share detail requests and comments wait until requested`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val state = state { name, params ->
            calls += name
            if (name == "getCommit") pending.await()
            defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        state.load("owner", "repo", "sha")
        assertTrue(state.loading.value)
        runCurrent()
        assertEquals(listOf("getCommit", "getRepository"), calls)
        pending.complete(Unit)
        runCurrent()
        state.load("owner", "repo", "sha")
        state.loadComments()
        state.loadComments()
        runCurrent()
        state.loadComments()
        runCurrent()
        assertEquals(listOf("getCommit", "getRepository", "getCommitCommentsPage"), calls)
        assertFalse(state.loading.value)
        assertFalse(state.commentsLoading.value)
    }

    @Test
    fun `same SHA in another repository cancels and ignores all late responses`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var cancelled = 0
        val state = state { name, params ->
            if (params[1] == "old") {
                try { awaitCancellation() } finally {
                    cancelled++
                    withContext(NonCancellable) { pending.await() }
                }
            }
            if (name == "getCommitCommentsPage") page(if (params[1] == "old") 1 else 2)
            else defaultResponse(name, params)
        }
        state.load("owner", "old", "same-sha")
        state.loadComments()
        runCurrent()
        state.load("owner", "new", "same-sha")
        state.loadComments()
        runCurrent()
        assertEquals(3, cancelled)
        assertEquals("owner/new", state.commit.value?.htmlUrl)
        assertEquals("new", state.repoInfo.value?.name)
        pending.complete(Unit)
        runCurrent()
        assertEquals("owner/new", state.commit.value?.htmlUrl)
        assertEquals("new", state.repoInfo.value?.name)
        assertEquals(listOf(2L), state.comments.value.map { it.id })
        assertFalse(state.loading.value)
        assertFalse(state.commentsLoading.value)
        assertNull(state.error.value)
    }

    @Test
    fun `owner is part of the key and a new commit reuses only matching repo metadata`() = runTest {
        val calls = mutableListOf<String>()
        val state = state { name, params -> calls += name; defaultResponse(name, params) }
        state.load("first", "repo", "sha")
        state.loadComments()
        runCurrent()
        state.load("first", "repo", "second-sha")
        assertTrue(state.comments.value.isEmpty())
        runCurrent()
        assertEquals(1, calls.count { it == "getRepository" })
        assertEquals(1, calls.count { it == "getCommitCommentsPage" })
        state.load("second", "repo", "second-sha")
        runCurrent()
        assertEquals("second/repo", state.commit.value?.htmlUrl)
        assertEquals("second/repo", state.repoInfo.value?.fullName)
        assertEquals(2, calls.count { it == "getRepository" })
    }

    @Test
    fun `load more cannot race a page and overlapping comment ids are deduplicated`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val pages = mutableListOf<Int>()
        val state = state { name, params ->
            if (name == "getCommitCommentsPage") {
                val number = params[3] as Int
                pages += number
                if (number == 1) { pending.await(); page(1, 2, next = true) } else page(2, 3)
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        state.loadComments()
        state.loadComments(more = true)
        runCurrent()
        assertEquals(listOf(1), pages)
        pending.complete(Unit)
        runCurrent()
        state.loadComments(more = true)
        state.loadComments(more = true)
        runCurrent()
        assertEquals(listOf(1, 2), pages)
        assertEquals(listOf(1L, 2L, 3L), state.comments.value.map { it.id })
        assertFalse(state.hasMoreComments.value)
        state.loadComments(more = true)
        runCurrent()
        assertEquals(2, pages.size)
    }

    @Test
    fun `failed append retains comments and retries the same page`() = runTest {
        val pages = mutableListOf<Int>()
        var fail = true
        val state = state { name, params ->
            if (name == "getCommitCommentsPage") {
                val number = params[3] as Int
                pages += number
                when {
                    number == 1 -> page(1, next = true)
                    fail -> { fail = false; throw IOException("offline") }
                    else -> page(1, 2)
                }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        state.loadComments()
        runCurrent()
        state.loadComments(more = true)
        runCurrent()
        assertEquals(listOf(1L), state.comments.value.map { it.id })
        assertNotNull(state.commentsError.value)
        state.retryComments()
        runCurrent()
        assertEquals(listOf(1, 2, 2), pages)
        assertEquals(listOf(1L, 2L), state.comments.value.map { it.id })
        assertNull(state.commentsError.value)
    }

    @Test
    fun `HTTP failures remain visible and retry does not loop on empty results`() = runTest {
        var fail = true
        var commentCalls = 0
        val state = state { name, params ->
            if (name == "getCommitCommentsPage") {
                commentCalls++
                if (fail) Response.error<List<GitHubApi.CommitComment>>(403, "denied".toResponseBody()) else page()
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        state.loadComments()
        runCurrent()
        assertNotNull(state.commentsError.value)
        state.loadComments()
        runCurrent()
        assertEquals(1, commentCalls)
        fail = false
        state.retryComments()
        runCurrent()
        assertNull(state.commentsError.value)
        assertFalse(state.hasMoreComments.value)
        state.loadComments()
        runCurrent()
        assertEquals(2, commentCalls)
    }

    @Test
    fun `comments posted before or during first page survive without duplicates`() = runTest {
        val pending = CompletableDeferred<Unit>()
        val state = state { name, params ->
            if (name == "getCommitCommentsPage") { pending.await(); page(1, 2) }
            else defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        val key = requireNotNull(state.key)
        state.addComment(key, GitHubApi.CommitComment(id = 3))
        state.loadComments()
        runCurrent()
        state.addComment(key, GitHubApi.CommitComment(id = 2))
        state.addComment(key, GitHubApi.CommitComment(id = 4))
        pending.complete(Unit)
        runCurrent()
        assertEquals(listOf(1L, 2L, 3L, 4L), state.comments.value.map { it.id })
        state.load("owner", "new", "sha")
        state.addComment(key, GitHubApi.CommitComment(id = 5))
        assertTrue(state.comments.value.isEmpty())
    }

    @Test
    fun `multi page refresh failure keeps content and retries the full loaded range`() = runTest {
        var refreshing = false
        var fail = true
        val pages = mutableListOf<Int>()
        val state = state { name, params ->
            if (name == "getCommitCommentsPage") {
                val number = params[3] as Int
                pages += number
                when {
                    refreshing && number == 2 && fail -> { fail = false; throw IOException("offline") }
                    number == 1 -> page(if (refreshing) 3 else 1, next = true)
                    else -> page(if (refreshing) 4 else 2)
                }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        state.loadComments()
        runCurrent()
        state.loadComments(more = true)
        runCurrent()
        assertEquals(listOf(1L, 2L), state.comments.value.map { it.id })
        refreshing = true
        state.load("owner", "repo", "sha", force = true)
        assertEquals(listOf(1L, 2L), state.comments.value.map { it.id })
        runCurrent()
        assertEquals(listOf(1L, 2L), state.comments.value.map { it.id })
        assertNotNull(state.commentsError.value)
        state.retryComments()
        runCurrent()
        assertEquals(listOf(1, 2, 1, 2, 1, 2), pages)
        assertEquals(listOf(3L, 4L), state.comments.value.map { it.id })
        assertNull(state.commentsError.value)
    }

    @Test
    fun `forced refresh ignores late successes and retains detail on later failures`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var detailCalls = 0
        val state = state { name, params ->
            if (name == "getCommit") {
                when (++detailCalls) {
                    1 -> { withContext(NonCancellable) { pending.await() }; GitHubApi.CommitDetail(sha = "old") }
                    2 -> GitHubApi.CommitDetail(sha = "new")
                    else -> throw IOException("offline")
                }
            } else defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        runCurrent()
        state.load("owner", "repo", "sha", force = true)
        runCurrent()
        assertEquals("new", state.commit.value?.sha)
        pending.complete(Unit)
        runCurrent()
        assertEquals("new", state.commit.value?.sha)
        state.load("owner", "repo", "sha", force = true)
        runCurrent()
        assertEquals("new", state.commit.value?.sha)
        assertNotNull(state.error.value)
        assertFalse(state.loading.value)
    }

    @Test
    fun `forced refresh does not fetch comments until the section was visited`() = runTest {
        var commentCalls = 0
        val state = state { name, params ->
            if (name == "getCommitCommentsPage") commentCalls++
            defaultResponse(name, params)
        }
        state.load("owner", "repo", "sha")
        runCurrent()
        state.load("owner", "repo", "sha", force = true)
        runCurrent()
        assertEquals(0, commentCalls)
        state.loadComments()
        runCurrent()
        state.load("owner", "repo", "sha", force = true)
        runCurrent()
        assertEquals(2, commentCalls)
    }
}
