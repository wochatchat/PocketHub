package com.pockethub.data.download

import android.content.Context
import com.pockethub.util.userMessage
import android.os.Environment
import com.pockethub.data.local.DownloadDao
import com.pockethub.data.local.DownloadEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadManager internal constructor(
    private val client: OkHttpClient,
    private val dao: DownloadDao,
    private val rootDirectory: () -> File,
    private val resolveDownloadUrl: suspend (String) -> String,
    private val exportDownload: suspend (DownloadEntity, File) -> Unit,
    private val deleteExport: suspend (String) -> Unit,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    @Inject constructor(
        @ApplicationContext appContext: Context,
        client: OkHttpClient,
        dao: DownloadDao,
        settings: com.pockethub.data.remote.SettingsRepository,
    ) : this(
        client = client,
        dao = dao,
        rootDirectory = { downloadRoot(appContext) },
        resolveDownloadUrl = { url ->
            com.pockethub.util.applyMirrorPrefix(url, settings.downloadMirrorPrefix.first())
        },
        exportDownload = { entity, source -> exportToUserFolder(appContext, settings, entity, source) },
        deleteExport = { fileName -> deleteExportedFile(appContext, settings, fileName) },
    )

    data class EnqueueRequest(
        val url: String,
        val fileName: String,
        val contentType: String,
        val sizeBytes: Long,
        val repoKey: String,
        val releaseTag: String = "",
    )

    private val queueSignals = Channel<Unit>(Channel.CONFLATED)
    private val cancelledUrls = ConcurrentHashMap.newKeySet<String>()
    private val taskMutex = Mutex()

    /** Completion listeners (e.g. the auto-install hook) — fired on the IO scope; keep them cheap. */
    private val completionListeners = java.util.concurrent.CopyOnWriteArraySet<(DownloadEntity) -> Unit>()

    fun addCompletionListener(listener: (DownloadEntity) -> Unit) { completionListeners += listener }
    fun removeCompletionListener(listener: (DownloadEntity) -> Unit) { completionListeners -= listener }

    /**
     * Bare client used for redirect hops. Built from scratch because OkHttp
     * cannot REMOVE inherited interceptors via newBuilder() — the shared
     * [client] carries [com.pockethub.data.remote.AuthInterceptor], which would
     * attach the GitHub Bearer token to the redirect target (Azure Blob / CDN),
     * and those hosts reject foreign tokens with 401.
     */
    private val redirectClient = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile private var currentJob: Job? = null
    @Volatile private var currentTaskUrl: String? = null
    @Volatile private var currentCall: Call? = null

    init {
        scope.launch {
            // The app may have been killed mid-download: any rows left in
            // IN_PROGRESS are stale. Reset them to QUEUED so the next drain
            // resumes them (the .part file on disk is kept for byte-range
            // resume). Runs before the drain loop so the first pass sees them.
            taskMutex.withLock {
                val stale = dao.flowByStates(listOf("IN_PROGRESS")).first()
                stale.forEach {
                    dao.updateExisting(it.copy(status = "QUEUED", errorMsg = "", updatedAt = System.currentTimeMillis()))
                }
            }
            for (ignored in queueSignals) drainQueue()
        }
        queueSignals.trySend(Unit)
    }

    fun allFlow(): Flow<List<DownloadEntity>> = dao.allFlow()
    fun flowByUrls(urls: List<String>): Flow<List<DownloadEntity>> = dao.flowByUrls(urls).distinctUntilChanged()
    /** Current row for [url], if any — used by callers to dedupe / restore UI state. */
    suspend fun byUrl(url: String): DownloadEntity? = dao.byUrl(url)
    fun activeFlow(): Flow<List<DownloadEntity>> =
        dao.flowByStates(listOf("QUEUED", "IN_PROGRESS", "FAILED"))
    fun doneFlow(): Flow<List<DownloadEntity>> = dao.flowByState("DONE")

    suspend fun get(url: String): DownloadEntity? = dao.byUrl(url)

    suspend fun enqueue(req: EnqueueRequest) {
        taskMutex.withLock {
            cancelledUrls.remove(req.url)
            val dir = File(rootDirectory(), req.repoKey.ifBlank { "common" })
            val destFile = File(dir, req.fileName)
            val existing = dao.byUrl(req.url)
            if (existing?.status == "IN_PROGRESS" || existing?.status == "QUEUED") return
            if (existing?.status == "DONE" && destFile.exists()) return

            val now = System.currentTimeMillis()
            dao.upsert(
                DownloadEntity(
                    url = req.url,
                    fileName = req.fileName,
                    contentType = req.contentType,
                    repoKey = req.repoKey,
                    releaseTag = req.releaseTag,
                    sizeBytes = req.sizeBytes,
                    localPath = destFile.absolutePath,
                    status = "QUEUED",
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        runNextIfIdle()
    }

    /**
     * Re-queue a failed/cancelled download. The `.part` file is kept so
     * [startDownload] resumes from the already-downloaded bytes via an HTTP
     * Range request; pass [fromScratch] = true (long-press "restart" style
     * actions) to delete it and start over.
     */
    suspend fun retry(url: String, fromScratch: Boolean = false) {
        taskMutex.withLock {
            val existing = dao.byUrl(url) ?: return
            if (existing.status == "IN_PROGRESS" || existing.status == "QUEUED") return
            cancelledUrls.remove(url)
            val part = destFileOrNull(existing)?.let { File(it.parentFile, "${it.name}.part") }
            if (fromScratch) part?.delete()
            val downloaded = part?.length() ?: 0L
            dao.updateExisting(existing.copy(
                status = "QUEUED",
                downloadedBytes = downloaded,
                progressPct = if (existing.sizeBytes > 0) {
                    (downloaded.toDouble() / existing.sizeBytes * 100).toInt().coerceIn(0, 100)
                } else 0,
                errorMsg = "",
                updatedAt = System.currentTimeMillis(),
            ))
        }
        runNextIfIdle()
    }

    suspend fun cancel(url: String) {
        taskMutex.withLock {
            val existing = dao.byUrl(url) ?: return
            cancelledUrls += url
            // Match the original task URL, even when the network uses a mirror.
            // Hold the queue lock until the old writer stops and deletion finishes.
            withContext(NonCancellable) {
                if (currentTaskUrl == url) {
                    currentJob?.cancel()
                    currentCall?.cancel()
                    currentJob?.join()
                }
                destFileOrNull(existing)?.let {
                    it.delete()
                    File(it.parentFile, "${it.name}.part").delete()
                }
                dao.deleteByUrl(url)
            }
            cancelledUrls.remove(url)
        }
        runNextIfIdle()
    }

    suspend fun removeCompleted(url: String) {
        val existing = dao.byUrl(url) ?: return
        destFileOrNull(existing)?.delete()
        deleteExport(existing.fileName)
        dao.deleteByUrl(url)
    }

    private fun destFileOrNull(entity: DownloadEntity): File? =
        entity.localPath.takeIf { it.isNotBlank() }?.let { File(it) }

    /** Directory where downloads for [repoKey] are stored. */
    fun dirFor(repoKey: String): File = File(rootDirectory(), repoKey.ifBlank { "common" })

    private fun runNextIfIdle() {
        queueSignals.trySend(Unit)
    }

    private suspend fun drainQueue() {
        while (true) {
            val job = taskMutex.withLock {
                val queued = dao.flowByStates(listOf("QUEUED")).first().firstOrNull() ?: return
                startDownload(queued).also {
                    currentTaskUrl = queued.url
                    currentJob = it
                    currentCall = null
                    it.start()
                }
            }
            job.join()
            taskMutex.withLock {
                if (currentJob === job) {
                    currentCall = null
                    currentJob = null
                    currentTaskUrl = null
                }
            }
        }
    }

    /**
     * Opens [url] following redirects manually:
     *
     * - The initial request goes through the shared [client] (in a
     *   no-redirect derived copy), so [com.pockethub.data.remote.AuthInterceptor]
     *   attaches the Bearer token — required because GitHub's artifact download
     *   URLs (`archive_download_url`) only authenticate on the API host
     *   (mandatory for private repos; public ones tolerate it).
     * - GitHub answers with 302 → signed Azure Blob / CDN URL whose query string
     *   already carries the authorization (SAS token). Those redirect targets
     *   REJECT a foreign `Authorization` header with 401, and OkHttp would
     *   otherwise copy the header across hosts — so each hop is issued via the
     *   bare [redirectClient] with no auth header attached.
     *
     * Returns the final call (usable for cancellation) and its response.
     *
     * When [rangeHeader] is non-null (byte-range resume), it is attached to
     * every hop — the signed redirect targets accept Range requests and the
     * bare client must carry the header explicitly because requests are
     * rebuilt per hop.
     */
    private suspend fun openDownload(url: String, rangeHeader: String? = null): Pair<Call, Response> {
        val baseReq = Request.Builder().url(url)
        if (rangeHeader != null) baseReq.header("Range", rangeHeader)
        var call = client.newBuilder().followRedirects(false)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
            .newCall(baseReq.build())
        currentCall = call
        currentCoroutineContext().ensureActive()
        var response = call.execute()
        var hops = 0
        while (response.isRedirect && hops < 5) {
            val nextUrl = response.header("Location")?.let { response.request.url.resolve(it) }
            response.close()
            if (nextUrl == null) throw IOException("Redirect missing Location header")
            val hopReq = Request.Builder().url(nextUrl)
            if (rangeHeader != null) hopReq.header("Range", rangeHeader)
            call = redirectClient.newCall(hopReq.build())
            currentCall = call
            currentCoroutineContext().ensureActive()
            response = call.execute()
            hops++
        }
        return call to response
    }

    private fun startDownload(entity: DownloadEntity): Job = scope.launch(start = CoroutineStart.LAZY) {
        val targetFile = File(entity.localPath)
        val destFile = File(targetFile.parentFile, "${targetFile.name}.part")
        val progress = DownloadProgress(entity) {
            if (dao.updateExisting(it) == 0) throw CancellationException("Download removed")
        }
        var completed = false
        var promotedBytes: Long? = null
        fun savedBytes(): Long = promotedBytes ?: destFile.length()
        try {
            targetFile.parentFile?.mkdirs()
            // Register the task before resolving settings so cancellation also works here.
            val url = resolveDownloadUrl(entity.url)
            var droppedStale = false  // 416: the stale .part was dropped once already
            var autoResumes = 0       // consecutive zero-progress failures so far
            var bytesAtAttemptStart = 0L
            while (true) {
                try {
                    // Byte-range resume: a leftover .part file (from a previous
                    // failure, cancel or app kill) requests only the missing
                    // tail. 206 → append; 200 → server ignored Range, restart.
                    val baseBytes = if (destFile.exists()) destFile.length() else 0L
                    bytesAtAttemptStart = baseBytes
                    currentCoroutineContext().ensureActive()
                    val (call, response) = openDownload(
                        url, if (baseBytes > 0) "bytes=$baseBytes-" else null,
                    )
                    currentCall = call

                    // Stale part that can no longer be satisfied (content
                    // changed server-side or the part was already complete):
                    // drop it and restart from scratch — exactly once, so a
                    // persisting 416 fails cleanly below.
                    if (response.code == 416 && baseBytes > 0 && !droppedStale) {
                        response.close()
                        destFile.delete()
                        droppedStale = true
                        continue
                    }

                    if (!response.isSuccessful) {
                        val code = response.code
                        response.close()
                        // Server-side hiccups (5xx) get the same auto-resume
                        // treatment as in-stream network errors.
                        if (code in 500..599 && autoResumes < MAX_AUTO_RESUME) {
                            autoResumes++
                            delay(minOf(AUTO_RESUME_BACKOFF_MS * autoResumes, MAX_BACKOFF_MS))
                            continue
                        }
                        currentCoroutineContext().ensureActive()
                        progress.fail(savedBytes(), "HTTP $code")
                        return@launch
                    }

                    response.use {
                        val resume = it.code == 206 && baseBytes > 0
                        val alreadyBytes = if (resume) baseBytes else 0L
                        val bodyLength = it.body?.contentLength()?.takeIf { size -> size >= 0 }
                        val totalBytes = when {
                            it.code == 206 -> it.header("Content-Range")
                                ?.let { range -> Regex("bytes .*/(\\d+)").find(range)?.groupValues?.get(1)?.toLongOrNull() }
                                ?: bodyLength?.let { length -> alreadyBytes + length }
                                ?: entity.sizeBytes
                            else -> bodyLength ?: entity.sizeBytes
                        }
                        val body = it.body ?: throw IOException("No body in response")
                        currentCoroutineContext().ensureActive()
                        progress.start(alreadyBytes, totalBytes)
                        val written = body.byteStream().use { input ->
                            copyDownloadBody(input, destFile, resume, alreadyBytes, totalBytes, progress)
                        }
                        currentCoroutineContext().ensureActive()

                        if (targetFile.exists()) targetFile.delete()
                        if (!destFile.renameTo(targetFile)) {
                            destFile.copyTo(targetFile, overwrite = true)
                            destFile.delete()
                        }
                        promotedBytes = written
                        val done = progress.complete(written)
                        completed = true
                        // Mirror into the user-chosen download folder (best-effort;
                        // the app-private copy above stays authoritative for APK
                        // install / artifact extraction flows).
                        exportDownload(done, targetFile)
                        completionListeners.forEach { runCatching { it(done) } }
                    }
                    break
                } catch (e: IOException) {
                    // A user-requested cancel surfaces as an OkHttp IOException —
                    // honour the cancelled set before any auto-resume.
                    if (cancelledUrls.contains(entity.url) || completed) return@launch
                    currentCoroutineContext().ensureActive()
                    // Transient network error mid-transfer: the .part file kept
                    // everything downloaded so far, so re-entering the loop
                    // re-issues the Range request and only fetches the tail.
                    // Any attempt that grew the file resets the budget — only
                    // repeated zero-progress failures give up.
                    autoResumes = if (destFile.length() > bytesAtAttemptStart) 0 else autoResumes + 1
                    if (autoResumes < MAX_AUTO_RESUME) {
                        delay(minOf(AUTO_RESUME_BACKOFF_MS * autoResumes, MAX_BACKOFF_MS))
                        continue
                    }
                    // Keep the .part file so retry() can byte-range resume.
                    progress.fail(savedBytes(), e.userMessage(e.javaClass.simpleName))
                    return@launch
                }
            }
        } catch (e: CancellationException) {
            // User removal deletes the part after this writer exits. Other
            // cancellation keeps its actual disk length available for retry.
            if (!cancelledUrls.contains(entity.url) && !completed) {
                withContext(NonCancellable) {
                    if (dao.byUrl(entity.url) != null) progress.fail(savedBytes(), "Cancelled")
                }
            }
            throw e
        } catch (e: Exception) {
            if (!cancelledUrls.contains(entity.url) && !completed) {
                currentCoroutineContext().ensureActive()
                progress.fail(savedBytes(), e.userMessage(e.javaClass.simpleName))
            }
        }
    }

    private companion object {
        /** Consecutive zero-progress auto-resume attempts before giving up.
         *  Attempts that DID grow the .part file reset the budget, so a long
         *  transfer survives unbounded hiccups on a flaky network. */
        const val MAX_AUTO_RESUME = 8

        /** Linear backoff between auto-resume attempts, multiplied by the attempt number. */
        const val AUTO_RESUME_BACKOFF_MS = 1_500L

        /** Upper bound for the backoff delay. */
        const val MAX_BACKOFF_MS = 15_000L
    }
}

private fun downloadRoot(context: Context): File = File(
    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
    "PocketHub",
).also { if (!it.exists()) it.mkdirs() }

/** SAF export remains best-effort; the internal download is authoritative. */
private suspend fun exportToUserFolder(
    context: Context,
    settings: com.pockethub.data.remote.SettingsRepository,
    entity: DownloadEntity,
    source: File,
) {
    val treeUri = settings.downloadFolderUri.first() ?: return
    runCatching {
        val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(
            context, android.net.Uri.parse(treeUri),
        ) ?: return
        root.findFile(source.name)?.delete()
        val mime = entity.contentType.takeIf { it.contains('/') } ?: "application/octet-stream"
        val doc = root.createFile(mime, source.name) ?: return
        context.contentResolver.openOutputStream(doc.uri)?.use { output ->
            source.inputStream().use { it.copyTo(output) }
        }
    }
}

/** Removing a completed download also removes its exported copy when accessible. */
private suspend fun deleteExportedFile(
    context: Context,
    settings: com.pockethub.data.remote.SettingsRepository,
    fileName: String,
) {
    val treeUri = settings.downloadFolderUri.first() ?: return
    runCatching {
        val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(
            context, android.net.Uri.parse(treeUri),
        ) ?: return
        root.findFile(fileName)?.delete()
    }
}
