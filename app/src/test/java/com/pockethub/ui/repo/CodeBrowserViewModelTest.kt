package com.pockethub.ui.repo

import com.pockethub.data.remote.GitHubApi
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CodeBrowserViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val failures = mutableListOf<String>()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun api(
        tree: suspend (String, String, String) -> GitHubApi.GitTreeResponse = { _, _, _ -> GitHubApi.GitTreeResponse() },
        branches: suspend (String) -> List<GitHubApi.Branch> = { emptyList() },
        commits: suspend (String, String?) -> List<GitHubApi.Commit> = { _, _ -> emptyList() },
    ): GitHubApi = Proxy.newProxyInstance(GitHubApi::class.java.classLoader, arrayOf(GitHubApi::class.java)) { _, method, args ->
        val parameters = requireNotNull(args)
        val request: suspend () -> Any = when (method.name) {
            "getRootContents" -> suspend { directory("a", "b", "next") }
            "getContents" -> suspend { directory("${parameters[2]}/a", "${parameters[2]}/b") }
            "getGitTree" -> suspend { tree(parameters[0] as String, parameters[1] as String, parameters[2] as String) }
            "getBranches" -> suspend { branches(parameters[1] as String) }
            "getCommits" -> suspend { commits(parameters[5] as String, parameters[4] as String?) }
            else -> error("Unexpected API call: ${method.name}")
        }
        @Suppress("UNCHECKED_CAST")
        request.startCoroutineUninterceptedOrReturn(parameters.last() as Continuation<Any>)
    } as GitHubApi

    private fun directory(vararg paths: String) = JsonArray(paths.map { path ->
        buildJsonObject { put("name", path.substringAfterLast('/')); put("path", path); put("type", "file") }
    })

    private fun viewModel(api: GitHubApi) = CodeBrowserViewModel(
        api, Json { ignoreUnknownKeys = true }, { action, _ -> failures.add(action) }, OkHttpClient(), dispatcher,
    )

    @Test
    fun `tree load is single flight and successful empty tree is cached`() = runTest(dispatcher) {
        var calls = 0
        val pending = CompletableDeferred<GitHubApi.GitTreeResponse>()
        val vm = viewModel(api(tree = { _, _, _ -> calls++; pending.await() }))
        vm.init("owner", "repo")
        vm.loadTree()
        vm.loadTree()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.state.value.isLoadingTree)
        pending.complete(GitHubApi.GitTreeResponse())
        advanceUntilIdle()
        vm.loadTree()
        advanceUntilIdle()
        assertEquals(1, calls)
        assertFalse(vm.state.value.isLoadingTree)
    }

    @Test
    fun `switching branch rejects late old tree and clears truncation`() = runTest(dispatcher) {
        val old = CompletableDeferred<GitHubApi.GitTreeResponse>()
        val vm = viewModel(api(tree = { _, _, ref ->
            if (ref == "HEAD") withContext(NonCancellable) { old.await() }
            else GitHubApi.GitTreeResponse(tree = listOf(GitHubApi.GitTreeEntry(path = "dev.kt")))
        }))
        vm.init("owner", "repo")
        vm.loadTree()
        runCurrent()
        vm.switchRef("dev")
        vm.loadTree()
        runCurrent()
        old.complete(GitHubApi.GitTreeResponse(tree = listOf(GitHubApi.GitTreeEntry(path = "old.kt")), truncated = true))
        advanceUntilIdle()
        assertEquals("dev", vm.state.value.ref)
        assertEquals(listOf("dev.kt"), vm.state.value.fullTree.map { it.path })
        assertFalse(vm.state.value.treeTruncated)
        assertTrue(failures.isEmpty())
    }

    @Test
    fun `switching repository rejects late tree and branch list`() = runTest(dispatcher) {
        val oldTree = CompletableDeferred<GitHubApi.GitTreeResponse>()
        val oldBranches = CompletableDeferred<List<GitHubApi.Branch>>()
        val vm = viewModel(api(
            tree = { _, repo, _ ->
                if (repo == "old") withContext(NonCancellable) { oldTree.await() }
                else GitHubApi.GitTreeResponse(tree = listOf(GitHubApi.GitTreeEntry(path = "new.kt")))
            },
            branches = { repo ->
                if (repo == "old") withContext(NonCancellable) { oldBranches.await() }
                else listOf(GitHubApi.Branch(name = "new-main"))
            },
        ))
        vm.init("owner", "old")
        vm.loadTree()
        vm.loadBranches()
        runCurrent()
        vm.init("owner", "new")
        vm.loadTree()
        vm.loadBranches()
        runCurrent()
        oldTree.complete(GitHubApi.GitTreeResponse(tree = listOf(GitHubApi.GitTreeEntry(path = "old.kt"))))
        oldBranches.complete(listOf(GitHubApi.Branch(name = "old-main")))
        advanceUntilIdle()
        assertEquals("new", vm.state.value.repo)
        assertEquals(listOf("new.kt"), vm.state.value.fullTree.map { it.path })
        assertEquals(listOf("new-main"), vm.state.value.branches.map { it.name })
        assertFalse(vm.state.value.isLoadingTree)
        assertFalse(vm.state.value.isLoadingBranches)
    }

    @Test
    fun `failed tree may retry and does not poison successful empty cache`() = runTest(dispatcher) {
        var calls = 0
        val vm = viewModel(api(tree = { _, _, _ -> if (++calls == 1) error("offline") else GitHubApi.GitTreeResponse() }))
        vm.init("owner", "repo")
        vm.loadTree()
        advanceUntilIdle()
        assertFalse(vm.state.value.isLoadingTree)
        assertEquals(listOf("loadTree"), failures)
        vm.loadTree()
        advanceUntilIdle()
        vm.loadTree()
        advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun `directory loads no timestamps until valid visible paths are reported`() = runTest(dispatcher) {
        val requests = mutableListOf<String>()
        val vm = viewModel(api(commits = { path, _ -> requests.add(path); emptyList() }))
        vm.init("owner", "repo")
        advanceUntilIdle()
        assertTrue(requests.isEmpty())
        vm.showVisibleCommits("other", "repo", null, "", listOf("a"))
        vm.showVisibleCommits("owner", "repo", "dev", "", listOf("a"))
        vm.showVisibleCommits("owner", "repo", null, "old", listOf("a"))
        advanceUntilIdle()
        assertTrue(requests.isEmpty())
        vm.showVisibleCommits("owner", "repo", null, "", listOf("a", "outside"))
        advanceUntilIdle()
        assertEquals(listOf("a"), requests)
    }

    @Test
    fun `directory switch keeps previous commit responses out of new state`() = runTest(dispatcher) {
        val pending = CompletableDeferred<List<GitHubApi.Commit>>()
        val record = GitHubApi.Commit(commit = GitHubApi.Commit.CommitInfo(
            committer = GitHubApi.Commit.CommitInfo.CommitAuthor(date = "2026-12-12T00:00:00Z"),
        ))
        val vm = viewModel(api(commits = { path, _ ->
            if (path == "a") withContext(NonCancellable) { pending.await() } else listOf(record)
        }))
        vm.init("owner", "repo")
        advanceUntilIdle()
        vm.showVisibleCommits("owner", "repo", null, "", listOf("a"))
        runCurrent()
        vm.listDir("next")
        runCurrent()
        vm.showVisibleCommits("owner", "repo", null, "next", listOf("next/b"))
        pending.complete(listOf(record))
        advanceUntilIdle()
        assertEquals("next", vm.state.value.currentPath)
        assertEquals(setOf("next/b"), vm.state.value.lastCommits.keys)
    }
}
