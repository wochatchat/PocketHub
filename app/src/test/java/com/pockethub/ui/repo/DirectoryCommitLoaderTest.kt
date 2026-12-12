package com.pockethub.ui.repo

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DirectoryCommitLoaderTest {
    private val key = DirectoryCommitLoader.Key("owner", "repo", "main", "")
    private val commit = CodeBrowserViewModel.LastCommit("", "2026-12-12T00:00:00Z")

    @Test
    fun `nothing is requested before visibility and repeated visibility is single flight`() = runTest {
        val requests = mutableListOf<String>()
        val pending = CompletableDeferred<CodeBrowserViewModel.LastCommit?>()
        val loader = DirectoryCommitLoader(this, { _, path -> requests.add(path); pending.await() }, { _, _ -> })
        loader.reset(key, listOf("a", "b", "c"))
        runCurrent()
        assertTrue(requests.isEmpty())
        loader.show(listOf("b", "b", "outside"))
        loader.show(listOf("b"))
        runCurrent()
        assertEquals(listOf("b"), requests)
        pending.complete(commit)
        advanceUntilIdle()
        loader.show(listOf("b"))
        advanceUntilIdle()
        assertEquals(listOf("b"), requests)
    }

    @Test
    fun `simultaneous results are published in one batch`() = runTest {
        val publications = mutableListOf<Map<String, CodeBrowserViewModel.LastCommit>>()
        val loader = DirectoryCommitLoader(this, { _, _ -> commit }, { _, result -> publications.add(result) })
        loader.reset(key, listOf("a", "b", "c", "d", "e"))
        loader.show(listOf("a", "b", "c", "d", "e"))
        runCurrent()
        assertEquals(1, publications.size) // Initial cache snapshot only.
        advanceTimeBy(99)
        runCurrent()
        assertEquals(1, publications.size)
        advanceUntilIdle()
        assertEquals(2, publications.size)
        assertEquals(setOf("a", "b", "c", "d", "e"), publications.last().keys)
    }

    @Test
    fun `revisit reuses cached commits and empty history without network calls`() = runTest {
        var calls = 0
        val publications = mutableListOf<Map<String, CodeBrowserViewModel.LastCommit>>()
        val loader = DirectoryCommitLoader(this, { _, path -> calls++; if (path == "empty") null else commit },
            { _, result -> publications.add(result) })
        loader.reset(key, listOf("a", "empty"))
        loader.show(listOf("a", "empty"))
        advanceUntilIdle()
        loader.reset(key.copy(directory = "other"), listOf("other/a"))
        loader.reset(key, listOf("a", "empty"))
        assertEquals(mapOf("a" to commit), publications.last())
        loader.show(listOf("a", "empty"))
        advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun `cache separates owner repo and branch`() = runTest {
        var calls = 0
        val loader = DirectoryCommitLoader(this, { _, _ -> calls++; commit }, { _, _ -> })
        for (requestKey in listOf(key, key.copy(owner = "other"), key.copy(repo = "other"), key.copy(ref = "dev"))) {
            loader.reset(requestKey, listOf("a"))
            loader.show(listOf("a"))
            advanceUntilIdle()
        }
        assertEquals(4, calls)
        loader.clearCache()
        loader.reset(key, listOf("a"))
        loader.show(listOf("a"))
        advanceUntilIdle()
        assertEquals(5, calls)
    }

    @Test
    fun `directory switch discards a late uncancellable response and pending publication`() = runTest {
        val pending = CompletableDeferred<CodeBrowserViewModel.LastCommit?>()
        val publications = mutableListOf<Pair<DirectoryCommitLoader.Key, Map<String, CodeBrowserViewModel.LastCommit>>>()
        var oldCalls = 0
        val loader = DirectoryCommitLoader(this, { requestKey, _ ->
            if (requestKey.directory.isEmpty()) { oldCalls++; withContext(NonCancellable) { pending.await() } } else commit
        }, { requestKey, result -> publications.add(requestKey to result) })
        loader.reset(key, listOf("a"))
        loader.show(listOf("a"))
        runCurrent()
        val next = key.copy(directory = "next")
        loader.reset(next, listOf("next/b"))
        loader.show(listOf("next/b"))
        pending.complete(commit)
        advanceUntilIdle()
        assertEquals(next to mapOf("next/b" to commit), publications.last())
        assertTrue(publications.filter { it.first == key }.all { it.second.isEmpty() })
        loader.reset(key, listOf("a"))
        loader.show(listOf("a"))
        advanceUntilIdle()
        assertEquals(2, oldCalls) // The cancelled response never populated cache.
    }

    @Test
    fun `leaving viewport cancels queued and active reads and allows return`() = runTest {
        val requested = mutableListOf<String>()
        val cancelled = mutableListOf<String>()
        val loader = DirectoryCommitLoader(this, { _, path ->
            requested.add(path)
            try { awaitCancellation() } finally { cancelled.add(path) }
        }, { _, _ -> })
        val paths = (1..10).map { "file$it" }
        loader.reset(key, paths)
        loader.show(paths)
        runCurrent()
        assertEquals(5, requested.size)
        loader.show(listOf("file10"))
        runCurrent()
        assertEquals(5, cancelled.size)
        assertEquals("file10", requested.last())
        assertFalse("file6" in requested)
        loader.show(emptyList())
        runCurrent()
        loader.show(listOf("file1"))
        runCurrent()
        assertEquals(2, requested.count { it == "file1" })
        loader.reset()
        advanceUntilIdle()
    }

    @Test
    fun `sixty request budget includes cancelled reads and concurrency stays bounded`() = runTest {
        var active = 0
        var maximum = 0
        var calls = 0
        val loader = DirectoryCommitLoader(this, { _, _ ->
            calls++
            active++
            maximum = maxOf(maximum, active)
            try { awaitCancellation() } finally { active-- }
        }, { _, _ -> })
        val paths = (1..100).map { "file$it" }
        loader.reset(key, paths)
        for (chunk in paths.chunked(5)) {
            loader.show(chunk)
            runCurrent()
        }
        assertEquals(60, calls)
        assertEquals(5, maximum)
        loader.reset()
        advanceUntilIdle()
        assertEquals(0, active)
    }

    @Test
    fun `failed timestamp does not retry in a scroll loop but can retry on revisit`() = runTest {
        var calls = 0
        val loader = DirectoryCommitLoader(this, { _, _ -> calls++; error("offline") }, { _, _ -> })
        loader.reset(key, listOf("a"))
        repeat(3) { loader.show(listOf("a")); advanceUntilIdle(); loader.show(emptyList()) }
        assertEquals(1, calls)
        loader.reset(key, listOf("a"))
        loader.show(listOf("a"))
        advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun `reset cancels a scheduled batch from the previous directory`() = runTest {
        val publications = mutableListOf<Map<String, CodeBrowserViewModel.LastCommit>>()
        val loader = DirectoryCommitLoader(this, { _, _ -> commit }, { _, result -> publications.add(result) })
        loader.reset(key, listOf("a"))
        loader.show(listOf("a"))
        runCurrent()
        loader.reset(key.copy(directory = "next"), listOf("next/b"))
        advanceUntilIdle()
        assertTrue(publications.all { it.isEmpty() })
    }
}
