package com.pockethub.ui.repo

import com.pockethub.data.download.ArtifactExtractor.ExtractedFile
import com.pockethub.data.local.DownloadEntity
import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

@OptIn(ExperimentalCoroutinesApi::class)
class WorkflowArtifactsStateTest {
    private val artifact = GitHubApi.Artifact(id = 1, name = "build", archiveDownloadUrl = "https://api.github.com/artifacts/1/zip")
    private val done = DownloadEntity(url = artifact.archiveDownloadUrl, localPath = "/downloads/build.zip", status = "DONE")
    private val files = listOf(ExtractedFile("build.apk", "/extracted/build.apk", 42))

    private fun fakeApi(fetch: suspend (String, String, Long, Int) -> List<GitHubApi.Artifact>): GitHubApi =
        Proxy.newProxyInstance(GitHubApi::class.java.classLoader, arrayOf(GitHubApi::class.java)) { _, method, args ->
            check(method.name == "getWorkflowRunArtifacts") { "Unexpected API call: ${method.name}" }
            val params = requireNotNull(args)
            val request: suspend () -> Any = {
                GitHubApi.ArtifactsResponse(artifacts = fetch(params[0] as String, params[1] as String, params[2] as Long, params[4] as Int))
            }
            @Suppress("UNCHECKED_CAST")
            request.startCoroutineUninterceptedOrReturn(params.last() as Continuation<Any>)
        } as GitHubApi

    private fun TestScope.state(
        api: GitHubApi = fakeApi { _, _, _, _ -> listOf(artifact) },
        downloads: MutableStateFlow<List<DownloadEntity>> = MutableStateFlow(emptyList()),
        loadFiles: suspend (String, GitHubApi.Artifact, DownloadEntity) -> List<ExtractedFile> = { _, _, _ -> files },
        onError: (String, Exception) -> Unit = { _, _ -> },
    ) = WorkflowArtifactsState(backgroundScope, api, { downloads }, loadFiles, onError)

    @Test
    fun `duplicate loads share one request and completed empty lists are cached`() = runTest {
        val pending = CompletableDeferred<List<GitHubApi.Artifact>>()
        var calls = 0
        val state = state(api = fakeApi { _, _, _, _ -> calls++; pending.await() })
        state.load("owner", "repo", 1)
        state.load("owner", "repo", 1)
        runCurrent()
        assertEquals(1, calls)
        pending.complete(emptyList())
        runCurrent()
        state.load("owner", "repo", 1)
        runCurrent()
        assertEquals(1, calls)
        assertFalse(state.loading.value)
    }

    @Test
    fun `changing repository cancels the old request and ignores its late result`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var cancelled = false
        val state = state(api = fakeApi { _, repo, _, _ ->
            if (repo == "old") {
                try { awaitCancellation() } finally {
                    cancelled = true
                    withContext(NonCancellable) { pending.await() }
                }
            }
            listOf(artifact.copy(name = repo))
        })
        state.load("owner", "old", 1)
        runCurrent()
        state.load("owner", "new", 1)
        runCurrent()
        assertTrue(cancelled)
        assertEquals("new", state.artifacts.value.single().artifact.name)
        pending.complete(Unit)
        runCurrent()
        assertEquals("new", state.artifacts.value.single().artifact.name)
        assertNull(state.error.value)
        assertFalse(state.loading.value)
    }

    @Test
    fun `pagination requests fixed pages and deduplicates overlapping artifacts`() = runTest {
        val pages = mutableListOf<Int>()
        val state = state(api = fakeApi { _, _, _, page ->
            pages += page
            if (page == 1) (1L..100L).map { artifact.copy(id = it) }
            else listOf(artifact.copy(id = 100), artifact.copy(id = 101))
        })
        state.load("owner", "repo", 1)
        runCurrent()
        assertEquals(listOf(1, 2), pages)
        assertEquals(101, state.artifacts.value.size)
    }

    @Test
    fun `a prior DONE snapshot restores once despite unrelated progress and refresh`() = runTest {
        val downloads = MutableStateFlow(listOf(done))
        val pending = CompletableDeferred<List<ExtractedFile>>()
        var diskCalls = 0
        val state = state(downloads = downloads, loadFiles = { repo, _, _ ->
            assertEquals("owner/repo", repo)
            diskCalls++
            pending.await()
        })
        state.load("owner", "repo", 1)
        runCurrent()
        assertTrue(state.artifacts.value.single().extracting)
        downloads.value = listOf(done.copy(updatedAt = 2), DownloadEntity(url = "other", progressPct = 50))
        runCurrent()
        assertEquals(1, diskCalls)
        pending.complete(files)
        runCurrent()
        assertEquals(files, state.artifacts.value.single().extractedFiles)
        assertFalse(state.artifacts.value.single().extracting)
        state.load("owner", "repo", 1, force = true)
        runCurrent()
        assertEquals(1, diskCalls)
        assertEquals(files, state.artifacts.value.single().extractedFiles)
    }

    @Test
    fun `failed extraction preserves downloaded zip and a repeated DONE snapshot does not retry`() = runTest {
        val downloads = MutableStateFlow(listOf(done))
        var diskCalls = 0
        var errors = 0
        val state = state(downloads = downloads, loadFiles = { _, _, _ ->
            diskCalls++
            throw IOException("bad zip")
        }, onError = { action, _ ->
            assertEquals("extractArtifact", action)
            errors++
        })
        state.load("owner", "repo", 1)
        runCurrent()
        val failed = state.artifacts.value.single()
        assertEquals(done, failed.download)
        assertNotNull(failed.extractError)
        assertFalse(failed.extracting)
        downloads.value = listOf(done.copy(updatedAt = 2))
        runCurrent()
        assertEquals(1, diskCalls)
        assertEquals(1, errors)
        assertNull(state.error.value)
    }

    @Test
    fun `a new DONE path invalidates prior extraction and restores the replacement`() = runTest {
        val downloads = MutableStateFlow(listOf(done))
        val state = state(downloads = downloads)
        state.load("owner", "repo", 1)
        runCurrent()
        assertEquals(files, state.artifacts.value.single().extractedFiles)
        downloads.value = listOf(done.copy(localPath = "/downloads/rebuilt.zip"))
        runCurrent()
        assertEquals(files, state.artifacts.value.single().extractedFiles)
        assertEquals("/downloads/rebuilt.zip", state.artifacts.value.single().download?.localPath)
    }

    @Test
    fun `download status resets extracted state and reactivation restores it`() = runTest {
        val downloads = MutableStateFlow(listOf(done))
        var diskCalls = 0
        val state = state(downloads = downloads, loadFiles = { _, _, _ -> diskCalls++; files })
        state.load("owner", "repo", 1)
        runCurrent()
        downloads.value = listOf(done.copy(status = "IN_PROGRESS", progressPct = 60))
        runCurrent()
        assertNull(state.artifacts.value.single().extractedFiles)
        downloads.value = listOf(done)
        runCurrent()
        assertEquals(files, state.artifacts.value.single().extractedFiles)
        assertEquals(2, diskCalls)
    }

    @Test
    fun `restore tap retries extraction failure without another download row`() = runTest {
        val downloads = MutableStateFlow(listOf(done))
        var attempts = 0
        val state = state(downloads = downloads, loadFiles = { _, _, _ ->
            if (attempts++ == 0) throw IOException("partial zip")
            files
        })
        state.load("owner", "repo", 1)
        runCurrent()
        assertNotNull(state.artifacts.value.single().extractError)
        state.restoreDownload("owner", "repo", 1, artifact, done)
        runCurrent()
        assertEquals(files, state.artifacts.value.single().extractedFiles)
        assertEquals(2, attempts)
    }

    @Test
    fun `switching runs cancels stale extraction and blocks its late completion`() = runTest {
        val second = artifact.copy(id = 2, archiveDownloadUrl = "https://api.github.com/artifacts/2/zip")
        val downloads = MutableStateFlow(listOf(done, done.copy(url = second.archiveDownloadUrl)))
        val pending = CompletableDeferred<Unit>()
        val state = state(api = fakeApi { _, _, runId, _ -> listOf(if (runId == 1L) artifact else second) },
            downloads = downloads, loadFiles = { _, requestedArtifact, _ ->
            if (requestedArtifact.id == 1L) {
                withContext(NonCancellable) { pending.await() }
            }
            listOf(ExtractedFile("${requestedArtifact.id}.apk", "/${requestedArtifact.id}.apk", 1))
        })
        state.load("owner", "repo", 1)
        runCurrent()
        assertTrue(state.artifacts.value.single().extracting)
        state.load("owner", "repo", 2)
        runCurrent()
        assertFalse(state.artifacts.value.single().extracting)
        assertEquals("2.apk", state.artifacts.value.single().extractedFiles?.single()?.name)
        pending.complete(Unit)
        runCurrent()
        assertEquals("2.apk", state.artifacts.value.single().extractedFiles?.single()?.name)
    }

    @Test
    fun `retry after page failure recovers without showing a stale error`() = runTest {
        var calls = 0
        val state = state(api = fakeApi { _, _, _, _ ->
            if (++calls == 1) error("network")
            listOf(artifact)
        })
        state.load("owner", "repo", 1)
        runCurrent()
        assertNotNull(state.error.value)
        state.load("owner", "repo", 1, force = true)
        runCurrent()
        assertNull(state.error.value)
        assertEquals("build", state.artifacts.value.single().artifact.name)
    }
}
