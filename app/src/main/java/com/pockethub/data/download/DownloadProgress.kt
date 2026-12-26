package com.pockethub.data.download

import com.pockethub.data.local.DownloadEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** Intermediate writes are bounded by elapsed time; transitions always persist immediately. */
internal class DownloadProgress(
    private val entity: DownloadEntity,
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000 },
    private val wallClockMs: () -> Long = System::currentTimeMillis,
    private val save: suspend (DownloadEntity) -> Unit,
) {
    private var totalBytes = entity.sizeBytes
    private var lastSavedBytes = entity.downloadedBytes
    private var lastSavedAt = elapsedMs()

    suspend fun start(downloadedBytes: Long, sizeBytes: Long) {
        totalBytes = sizeBytes
        persist(downloadedBytes, "IN_PROGRESS")
    }

    suspend fun advance(downloadedBytes: Long) {
        val now = elapsedMs()
        if (downloadedBytes != lastSavedBytes && now - lastSavedAt >= INTERVAL_MS) {
            persist(downloadedBytes, "IN_PROGRESS")
        }
    }

    suspend fun complete(downloadedBytes: Long): DownloadEntity {
        if (totalBytes <= 0) totalBytes = downloadedBytes
        return persist(downloadedBytes, "DONE")
    }

    suspend fun fail(downloadedBytes: Long, message: String): DownloadEntity =
        persist(downloadedBytes, "FAILED", message)

    private suspend fun persist(downloadedBytes: Long, status: String, error: String = ""): DownloadEntity {
        val pct = when {
            status == "DONE" -> 100
            totalBytes > 0 -> (downloadedBytes.toDouble() / totalBytes * 100).toInt().coerceIn(0, 100)
            else -> 0
        }
        val updated = entity.copy(
            status = status,
            sizeBytes = totalBytes,
            downloadedBytes = downloadedBytes,
            progressPct = pct,
            errorMsg = error,
            updatedAt = wallClockMs(),
        )
        save(updated)
        lastSavedBytes = downloadedBytes
        lastSavedAt = elapsedMs()
        return updated
    }

    private companion object {
        const val INTERVAL_MS = 400L
    }
}

/** The part file is authoritative for resume; cancellation is checked between every chunk. */
internal suspend fun copyDownloadBody(
    input: InputStream,
    part: File,
    resume: Boolean,
    alreadyBytes: Long,
    totalBytes: Long,
    progress: DownloadProgress,
): Long {
    var downloaded = alreadyBytes
    FileOutputStream(part, resume).use { output ->
        val buffer = ByteArray(16 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            currentCoroutineContext().ensureActive()
            if (read == -1) break
            output.write(buffer, 0, read)
            downloaded += read
            progress.advance(downloaded)
        }
    }
    if (totalBytes > 0 && downloaded < totalBytes) {
        throw IOException("Truncated download: $downloaded/$totalBytes")
    }
    return downloaded
}
