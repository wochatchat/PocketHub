package com.pockethub.ui.repo

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.download.ArtifactExtractor
import com.pockethub.data.download.DownloadManager
import com.pockethub.data.local.DownloadEntity
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Detail page for a single GitHub Actions workflow run.
 *
 * Loads the run metadata itself plus its jobs (with per-step status). Provides
 * cancel + rerun for runs not yet finished / completed respectively. Per-job log
 * fetching is intentionally best-effort — GitHub returns a 302 to a signed zip
 * URL; the VM converts it into a "view logs in browser" URL rather than
 * unzipping on-device.
 *
 * Also surfaces the run's build artifacts: the artifact list comes from
 * `GET …/actions/runs/{id}/artifacts` (everything a workflow uploaded via
 * `actions/upload-artifact`, regardless of format). Downloading goes through
 * [DownloadManager] so it reuses the queue / progress / retry UI; once the zip
 * lands, [ArtifactExtractor] unpacks it and the run screen shows the file list.
 */
@HiltViewModel
class WorkflowRunDetailViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
    private val downloadManager: DownloadManager,
    private val extractor: ArtifactExtractor,
) : ViewModel() {

    /** One artifact as shown on the run detail screen (download/extract state attached). */
    data class ArtifactUi(
        val artifact: GitHubApi.Artifact,
        val download: DownloadEntity? = null,
        val extractedFiles: List<ArtifactExtractor.ExtractedFile>? = null,
        val extracting: Boolean = false,
        val extractError: String? = null,
    )

    private val _run = MutableStateFlow<GitHubApi.WorkflowRun?>(null)
    val run: StateFlow<GitHubApi.WorkflowRun?> = _run

    private val _jobs = MutableStateFlow<List<GitHubApi.WorkflowJob>>(emptyList())
    val jobs: StateFlow<List<GitHubApi.WorkflowJob>> = _jobs

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage

    private val artifactState = WorkflowArtifactsState(
        scope = viewModelScope,
        api = api,
        downloadsForUrls = { urls -> downloadManager.flowByUrls(urls.toList()) },
        loadFiles = { repoKey, artifact, download ->
            withContext(Dispatchers.IO) {
                val destDir = File(
                    downloadManager.dirFor(repoKey),
                    "extracted/${artifact.name}-${artifact.id}",
                )
                extractor.restoreOrExtract(File(download.localPath), destDir)
            }
        },
        reportError = { action, error -> issueReporter.reportError("WorkflowRunDetail", action, error) },
    )
    val artifacts: StateFlow<List<ArtifactUi>> = artifactState.artifacts
    val artifactsLoading: StateFlow<Boolean> = artifactState.loading
    val artifactsError: StateFlow<String?> = artifactState.error

    private var loadedOwner: String? = null
    private var loadedRepo: String? = null
    private var loadedRunId: Long? = null

    private var runLoadJob: Job? = null
    private var jobsLoadJob: Job? = null
    private var runRequestId = 0L

    fun loadRun(owner: String, repo: String, runId: Long, force: Boolean = false) {
        val sameRun = loadedOwner == owner && loadedRepo == repo && loadedRunId == runId
        if (!force && sameRun && (_run.value != null || runLoadJob?.isActive == true || jobsLoadJob?.isActive == true)) return
        val request = ++runRequestId
        runLoadJob?.cancel()
        jobsLoadJob?.cancel()
        loadedOwner = owner; loadedRepo = repo; loadedRunId = runId
        if (!sameRun) {
            _run.value = null
            _jobs.value = emptyList()
        }
        _isLoading.value = true
        _error.value = null
        runLoadJob = viewModelScope.launch {
            try {
                val run = api.getWorkflowRun(owner, repo, runId)
                currentCoroutineContext().ensureActive()
                if (request == runRequestId) _run.value = run
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == runRequestId) {
                    issueReporter.reportError("WorkflowRunDetail", "loadRun", e)
                    _error.value = e.userMessage("Failed to load workflow run")
                }
            } finally {
                if (request == runRequestId) _isLoading.value = false
            }
        }
        // Jobs are independent of metadata; start both requests immediately.
        jobsLoadJob = viewModelScope.launch {
            try {
                val jobs = api.getWorkflowRunJobs(owner, repo, runId).jobs
                currentCoroutineContext().ensureActive()
                if (request == runRequestId) {
                    _jobs.value = jobs
                    if (jobs.isEmpty() && _error.value == null) _error.value = "No jobs"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == runRequestId && _error.value == null) {
                    _error.value = e.userMessage("Failed to load jobs")
                }
            }
        }
    }

    fun loadArtifacts(owner: String, repo: String, runId: Long) {
        artifactState.load(owner, repo, runId)
    }

    /** Queue an artifact zip download through the shared download manager. */
    fun downloadArtifact(owner: String, repo: String, runId: Long, artifact: GitHubApi.Artifact) {
        if (artifact.expired) return
        val safeName = artifact.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        viewModelScope.launch {
            val existing = downloadManager.byUrl(artifact.archiveDownloadUrl)
            // Reuse a completed zip; a tap after an extraction error retries
            // the disk work without queueing another network download.
            if (existing?.status == "DONE" && withContext(Dispatchers.IO) { File(existing.localPath).isFile }) {
                artifactState.restoreDownload(owner, repo, runId, artifact, existing)
                return@launch
            }
            downloadManager.enqueue(
                DownloadManager.EnqueueRequest(
                    url = artifact.archiveDownloadUrl,
                    fileName = "$safeName-${artifact.id}.zip",
                    contentType = "application/zip",
                    sizeBytes = artifact.sizeInBytes,
                    repoKey = "$owner/$repo",
                    releaseTag = "run #$runId",
                )
            )
        }
    }

    /** Re-download an artifact whose download failed earlier. */
    fun retryArtifactDownload(artifact: GitHubApi.Artifact) {
        val dl = artifacts.value.firstOrNull { it.artifact.id == artifact.id }?.download ?: return
        viewModelScope.launch { downloadManager.retry(dl.url) }
    }

    /** Re-run just the artifact list fetch. */
    fun retryArtifacts(owner: String, repo: String, runId: Long) {
        artifactState.load(owner, repo, runId, force = true)
    }

    /** Cancel a queued or in-progress run; surface success / failure to UI. */
    fun cancelRun() {
        val owner = loadedOwner ?: return
        val repo = loadedRepo ?: return
        val runId = loadedRunId ?: return
        viewModelScope.launch {
            runCatching { api.cancelWorkflowRun(owner, repo, runId) }
                .onSuccess { resp ->
                    _actionMessage.update {
                        if (resp.isSuccessful || resp.code() == 409) "Cancellation requested"
                        else "Cancel failed (${resp.code()})"
                    }
                    if (resp.isSuccessful) loadRunForced(owner, repo, runId)
                }
                .onFailure { e -> _actionMessage.update { e.userMessage("Cancellation failed") } }
        }
    }

    /** Re-run a completed run (works for any terminal run). */
    fun rerunRun() {
        val owner = loadedOwner ?: return
        val repo = loadedRepo ?: return
        val runId = loadedRunId ?: return
        viewModelScope.launch {
            runCatching { api.rerunWorkflowRun(owner, repo, runId) }
                .onSuccess { resp ->
                    _actionMessage.update {
                        if (resp.isSuccessful) "Re-run triggered"
                        else "Re-run failed (${resp.code()})"
                    }
                    if (resp.isSuccessful) loadRunForced(owner, repo, runId)
                }
                .onFailure { e -> _actionMessage.update { e.userMessage("Re-run failed") } }
        }
    }

    private fun loadRunForced(owner: String, repo: String, runId: Long) {
        loadRun(owner, repo, runId, force = true)
    }

    fun retry(owner: String, repo: String, runId: Long) {
        loadRun(owner, repo, runId, force = true)
    }

    fun clearActionMessage() { _actionMessage.update { null } }
}
