package com.pockethub.ui.repo

import com.pockethub.data.download.ArtifactExtractor.ExtractedFile
import com.pockethub.data.local.DownloadEntity
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.repo.WorkflowRunDetailViewModel.ArtifactUi
import com.pockethub.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Main-thread state owner; disk work belongs to [loadFiles], never a StateFlow update. */
internal class WorkflowArtifactsState(
    private val scope: CoroutineScope,
    private val api: GitHubApi,
    private val downloadsForUrls: (Set<String>) -> Flow<List<DownloadEntity>>,
    private val loadFiles: suspend (String, GitHubApi.Artifact, DownloadEntity) -> List<ExtractedFile>,
    private val reportError: (String, Exception) -> Unit,
) {
    private data class RunKey(val owner: String, val repo: String, val id: Long)

    private val _artifacts = MutableStateFlow<List<ArtifactUi>>(emptyList())
    val artifacts = _artifacts.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private var runKey: RunKey? = null
    private var generation = 0L
    private var requestId = 0L
    private var loaded = false
    private var loadJob: Job? = null
    private var downloadsJob: Job? = null
    private val extractionJobs = mutableMapOf<String, Job>()

    fun load(owner: String, repo: String, runId: Long, force: Boolean = false) {
        val key = RunKey(owner, repo, runId)
        if (!force && key == runKey && (loaded || loadJob?.isActive == true)) return
        val request = ++requestId
        loadJob?.cancel()
        if (key != runKey) {
            generation++
            downloadsJob?.cancel()
            downloadsJob = null
            extractionJobs.values.toList().forEach { it.cancel() }
            extractionJobs.clear()
            runKey = key
            loaded = false
            _artifacts.value = emptyList()
        }
        _loading.value = true
        _error.value = null
        loadJob = scope.launch {
            try {
                val all = linkedMapOf<Long, GitHubApi.Artifact>()
                for (page in 1..5) {
                    val response = api.getWorkflowRunArtifacts(owner, repo, runId, perPage = 100, page = page)
                    currentCoroutineContext().ensureActive()
                    if (request != requestId) return@launch
                    response.artifacts.forEach { all[it.id] = it }
                    if (response.artifacts.size < 100) break
                }
                val previous = _artifacts.value.associateBy { it.artifact.id }
                _artifacts.value = all.values.map { artifact ->
                    previous[artifact.id]
                        ?.takeIf { it.artifact.archiveDownloadUrl == artifact.archiveDownloadUrl }
                        ?.copy(artifact = artifact)
                        ?: ArtifactUi(artifact)
                }
                loaded = true
                val urls = all.values.mapTo(mutableSetOf()) { it.archiveDownloadUrl }
                extractionJobs.keys.toList().filter { it !in urls }.forEach { url ->
                    extractionJobs.remove(url)?.cancel()
                }
                // Room immediately supplies its latest snapshot on each collection,
                // including DONE rows emitted before the API list was available.
                downloadsJob?.cancel()
                downloadsJob = if (all.isEmpty()) null else scope.launch {
                    downloadsForUrls(urls).collect { snapshot ->
                        currentCoroutineContext().ensureActive()
                        synchronizeDownloads(snapshot)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (request == requestId) {
                    reportError("loadArtifacts", e)
                    _error.value = e.userMessage("Failed to load artifacts")
                }
            } finally {
                if (request == requestId) _loading.value = false
            }
        }
    }

    private fun synchronizeDownloads(downloads: List<DownloadEntity>) {
        val byUrl = downloads.associateBy { it.url }
        val toExtract = mutableListOf<ArtifactUi>()
        _artifacts.value = _artifacts.value.map { ui ->
            val download = byUrl[ui.artifact.archiveDownloadUrl]
            if (download == ui.download) return@map ui
            val sameCompletedZip = ui.download?.let { old ->
                old.status == "DONE" && download?.status == "DONE" && old.localPath == download.localPath
            } == true
            if (sameCompletedZip) return@map ui.copy(download = download)
            extractionJobs.remove(ui.artifact.archiveDownloadUrl)?.cancel()
            val next = ui.copy(
                download = download,
                extractedFiles = null,
                extracting = download?.status == "DONE",
                extractError = null,
            )
            if (next.extracting) toExtract += next
            next
        }
        // Publish extracting=true before any disk work starts; metadata-only
        // Room updates for the same DONE zip preserve the restored file list.
        toExtract.forEach(::startExtraction)
    }

    /** A tap on an existing DONE zip explicitly retries restoration / extraction. */
    fun restoreDownload(
        owner: String,
        repo: String,
        runId: Long,
        artifact: GitHubApi.Artifact,
        download: DownloadEntity,
    ) {
        if (runKey != RunKey(owner, repo, runId) || download.status != "DONE") return
        val current = _artifacts.value.firstOrNull {
            it.artifact.id == artifact.id && it.artifact.archiveDownloadUrl == download.url
        } ?: return
        if (current.download == download && (current.extracting || current.extractedFiles != null)) return
        val next = current.copy(download = download, extractedFiles = null, extracting = true, extractError = null)
        replaceArtifact(next)
        extractionJobs.remove(download.url)?.cancel()
        startExtraction(next)
    }

    private fun startExtraction(ui: ArtifactUi) {
        val key = runKey ?: return
        val download = ui.download ?: return
        val version = generation
        val url = download.url
        // Register before starting: an immediate cache hit must not leave a
        // completed job in the map or race a second download emission.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val files = loadFiles("${key.owner}/${key.repo}", ui.artifact, download)
                currentCoroutineContext().ensureActive()
                finishExtraction(version, ui) { it.copy(extracting = false, extractedFiles = files, extractError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                if (version == generation) {
                    reportError("extractArtifact", e)
                    finishExtraction(version, ui) {
                        it.copy(extracting = false, extractError = e.userMessage("Extraction failed"))
                    }
                }
            } finally {
                if (extractionJobs[url] === currentCoroutineContext()[Job]) extractionJobs.remove(url)
            }
        }
        extractionJobs[url] = job
        job.start()
    }

    private fun finishExtraction(version: Long, expected: ArtifactUi, transform: (ArtifactUi) -> ArtifactUi) {
        if (version != generation) return
        _artifacts.value = _artifacts.value.map { current ->
            if (current.artifact.id == expected.artifact.id && current.extracting &&
                current.download?.status == "DONE" && current.download.localPath == expected.download?.localPath) {
                transform(current)
            } else current
        }
    }

    private fun replaceArtifact(next: ArtifactUi) {
        _artifacts.value = _artifacts.value.map { if (it.artifact.id == next.artifact.id) next else it }
    }
}
