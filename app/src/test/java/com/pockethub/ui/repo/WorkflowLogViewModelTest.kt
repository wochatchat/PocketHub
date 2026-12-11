package com.pockethub.ui.repo

import androidx.lifecycle.SavedStateHandle
import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

@OptIn(ExperimentalCoroutinesApi::class)
class WorkflowLogViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun api(
        jobs: suspend () -> List<GitHubApi.WorkflowJob>,
        logs: suspend (Long) -> Response<Unit> = { Response.success(Unit) },
    ): GitHubApi {
        return Proxy.newProxyInstance(GitHubApi::class.java.classLoader, arrayOf(GitHubApi::class.java)) { _, method, args ->
            val parameters = requireNotNull(args)
            val request: suspend () -> Any = when (method.name) {
                "getWorkflowRunJobs" -> suspend { GitHubApi.WorkflowJobsResponse(jobs = jobs()) }
                "getWorkflowJobLogsUrl" -> suspend { logs(parameters[2] as Long) }
                else -> error("Unexpected API call: ${method.name}")
            }
            @Suppress("UNCHECKED_CAST")
            request.startCoroutineUninterceptedOrReturn(parameters.last() as Continuation<Any>)
        } as GitHubApi
    }

    private fun viewModel(api: GitHubApi) = WorkflowLogViewModel(
        api,
        SavedStateHandle(mapOf("owner" to "owner", "repo" to "repo", "runId" to 1L, "jobId" to 10L)),
        OkHttpClient(),
    )

    @Test
    fun `refresh reuses the initial request while it is running`() = runTest(dispatcher) {
        val pending = CompletableDeferred<List<GitHubApi.WorkflowJob>>()
        var calls = 0
        val vm = viewModel(api(jobs = { calls++; pending.await() }))
        runCurrent()
        val first = vm.refresh()
        assertSame(first, vm.refresh())
        assertEquals(1, calls)
        pending.complete(listOf(GitHubApi.WorkflowJob(id = 10, status = "in_progress")))
        advanceUntilIdle()
        assertFalse(vm.state.value.loading)
        assertEquals("in_progress", vm.currentJob()?.status)
    }

    @Test
    fun `switching jobs cancels the previous request and keeps the new status`() = runTest(dispatcher) {
        var calls = 0
        var cancelled = false
        val vm = viewModel(api(jobs = {
            calls++
            if (calls == 1) {
                try { awaitCancellation() } finally { cancelled = true }
            }
            listOf(GitHubApi.WorkflowJob(id = 20, status = "completed"))
        }))
        runCurrent()
        vm.setExpanded(setOf(1, 2))
        vm.load(20)
        advanceUntilIdle()
        assertTrue(cancelled)
        assertTrue(vm.expandedSteps.value.isEmpty())
        assertEquals(20L, vm.state.value.jobId)
        assertEquals("completed", vm.currentJob()?.status)
        // No redirect means no log yet; metadata must still reach the UI.
        assertTrue(vm.state.value.notFound)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `cancelled log lookup does not surface as a load failure`() = runTest(dispatcher) {
        val vm = viewModel(api(
            jobs = { listOf(GitHubApi.WorkflowJob(id = 10)) },
            logs = { throw CancellationException("left screen") },
        ))
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.notFound)
    }

    @Test
    fun `parser keeps step boundaries continuations CRLF and BOM`() {
        val job = GitHubApi.WorkflowJob(steps = listOf(
            GitHubApi.WorkflowStep(number = 1, name = "Setup", startedAt = "2026-12-11T00:00:00Z"),
            GitHubApi.WorkflowStep(number = 2, name = "Build", startedAt = "2026-12-11T00:00:02Z"),
        ))
        val parsed = WorkflowLogViewModel.parseLog(
            "\uFEFF2026-12-11T00:00:00Z setup\r\ncontinuation\r\n2026-12-11T00:00:02Z build\r\n",
            false, job,
        )
        assertEquals(listOf(" setup", "continuation", " build", ""), parsed.lines)
        assertEquals(parsed.epochMs[0], parsed.epochMs[1])
        assertEquals(0, parsed.sections[0].startLine)
        assertEquals(2, parsed.sections[0].endLine)
        assertEquals(2, parsed.sections[1].startLine)
        assertEquals(4, parsed.sections[1].endLine)
    }
}
