package com.pockethub.ui.offline

import androidx.lifecycle.SavedStateHandle
import com.pockethub.data.offline.OfflineRepoTree
import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class OfflineCodeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val root = File("/offline/repo")

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun viewModel(
        tree: suspend (String) -> OfflineRepoTree? = { OfflineRepoTree(root, emptyList()) },
        read: suspend (File, String) -> String? = { _, path -> path },
    ) = OfflineCodeViewModel(tree, read, SavedStateHandle(mapOf("url" to "archive-url", "name" to "repo")))

    private fun file(path: String) = GitHubApi.ContentEntry(path = path, name = path.substringAfterLast('/'))

    @Test
    fun `tree requests share one load and successful empty tree is retained`() = runTest(dispatcher) {
        val pending = CompletableDeferred<OfflineRepoTree>()
        var calls = 0
        val vm = viewModel(tree = { url ->
            assertEquals("archive-url", url)
            calls++
            pending.await()
        })
        vm.loadTree()
        vm.loadTree()
        assertTrue(vm.state.value.isLoadingTree)
        runCurrent()
        assertEquals(1, calls)
        pending.complete(OfflineRepoTree(root, emptyList()))
        advanceUntilIdle()
        vm.loadTree()
        advanceUntilIdle()
        assertEquals(1, calls)
        assertFalse(vm.state.value.isLoadingTree)
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `extraction and scan failures stop loading and allow retry`() = runTest(dispatcher) {
        var calls = 0
        val entries = listOf(GitHubApi.GitTreeEntry(path = "readme.md"))
        val vm = viewModel(tree = {
            when (++calls) {
                1 -> null
                2 -> throw IOException("corrupt archive")
                else -> OfflineRepoTree(root, entries)
            }
        })
        repeat(2) {
            vm.loadTree()
            advanceUntilIdle()
            assertEquals("extract_failed", vm.state.value.error)
            assertFalse(vm.state.value.isLoadingTree)
            assertFalse(vm.state.value.isLoading)
        }
        vm.loadTree()
        advanceUntilIdle()
        assertEquals(entries, vm.state.value.fullTree)
        assertNull(vm.state.value.error)
        vm.loadTree()
        advanceUntilIdle()
        assertEquals(3, calls)
    }

    @Test
    fun `opening another file cancels previous read and keeps latest content`() = runTest(dispatcher) {
        var cancelled = false
        val pending = CompletableDeferred<String>()
        val vm = viewModel(read = { _, path ->
            if (path == "old.kt") {
                try {
                    pending.await()
                } finally {
                    cancelled = true
                }
            } else "new content"
        })
        vm.loadTree()
        advanceUntilIdle()
        vm.openFile(file("old.kt"))
        runCurrent()
        vm.openFile(file("new.kt"))
        assertEquals("new.kt", vm.state.value.viewingFile?.path)
        assertNull(vm.state.value.fileContent)
        advanceUntilIdle()
        assertTrue(cancelled)
        assertEquals("new content", vm.state.value.fileContent)
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `late uncancellable content cannot stop latest loading or replace its result`() = runTest(dispatcher) {
        val old = CompletableDeferred<String>()
        val latest = CompletableDeferred<String>()
        val vm = viewModel(read = { _, path ->
            if (path == "old.kt") withContext(NonCancellable) { old.await() } else latest.await()
        })
        vm.loadTree()
        advanceUntilIdle()
        vm.openFile(file("old.kt"))
        runCurrent()
        vm.openFile(file("latest.kt"))
        runCurrent()
        old.complete("late content")
        runCurrent()
        assertTrue(vm.state.value.isLoading)
        assertNull(vm.state.value.fileContent)
        assertEquals("latest.kt", vm.state.value.viewingFile?.path)
        latest.complete("latest content")
        advanceUntilIdle()
        assertEquals("latest content", vm.state.value.fileContent)
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `late old failure cannot clear latest content or publish an error`() = runTest(dispatcher) {
        val old = CompletableDeferred<Unit>()
        val vm = viewModel(read = { _, path ->
            if (path == "old.kt") {
                withContext(NonCancellable) { old.await() }
                throw IOException("old failure")
            } else "latest"
        })
        vm.loadTree()
        advanceUntilIdle()
        vm.openFile(file("old.kt"))
        runCurrent()
        vm.openFile(file("latest.kt"))
        runCurrent()
        old.complete(Unit)
        advanceUntilIdle()
        assertEquals("latest", vm.state.value.fileContent)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `unpreviewable and failed reads stop loading and can retry the same file`() = runTest(dispatcher) {
        var calls = 0
        val vm = viewModel(read = { _, _ ->
            when (++calls) {
                1 -> null
                2 -> throw IOException("file disappeared")
                else -> "recovered"
            }
        })
        vm.openFile(file("body.txt"))
        advanceUntilIdle()
        assertEquals(0, calls)
        vm.loadTree()
        advanceUntilIdle()
        repeat(2) {
            vm.openFile(file("body.txt"))
            advanceUntilIdle()
            assertFalse(vm.state.value.isLoading)
            assertNull(vm.state.value.fileContent)
            assertEquals("unpreviewable", vm.state.value.error)
        }
        vm.openFile(file("body.txt"))
        advanceUntilIdle()
        assertEquals("recovered", vm.state.value.fileContent)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `cancelled tree load clears busy state without reporting extraction failure`() = runTest(dispatcher) {
        var calls = 0
        val vm = viewModel(tree = {
            if (++calls == 1) throw CancellationException("left screen")
            OfflineRepoTree(root, emptyList())
        })
        vm.loadTree()
        advanceUntilIdle()
        assertFalse(vm.state.value.isLoadingTree)
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.error)
        vm.loadTree()
        advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun `same file does not launch duplicate active read`() = runTest(dispatcher) {
        val pending = CompletableDeferred<String>()
        var calls = 0
        val vm = viewModel(read = { _, _ -> calls++; pending.await() })
        vm.loadTree()
        advanceUntilIdle()
        vm.openFile(file("same.kt"))
        vm.openFile(file("same.kt"))
        runCurrent()
        assertEquals(1, calls)
        pending.complete("same")
        advanceUntilIdle()
        assertEquals("same", vm.state.value.fileContent)
    }
}
