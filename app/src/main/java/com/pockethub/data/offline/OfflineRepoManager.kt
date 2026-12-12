package com.pockethub.data.offline

import android.content.Context
import com.pockethub.data.local.DownloadEntity
import com.pockethub.data.download.DownloadManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline repository browsing: turns finished zip downloads (release source
 * archives, workflow artifacts) into browsable, fully-offline code trees.
 *
 * Extraction is lazy — a zip is unpacked into `filesDir/offline/<key>/` the
 * first time the user opens it, and kept for subsequent visits. Everything
 * below runs on local storage only; no network call ever happens here, so
 * the screens built on this manager work with the radio off.
 */
@Singleton
class OfflineRepoManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val downloads: DownloadManager,
) {
    private val storage = OfflineRepoStorage()

    /** Stable per-URL key used as the extraction directory name. */
    fun keyFor(url: String): String =
        MessageDigest.getInstance("MD5").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)

    /** DONE downloads whose file is a zip archive (still on disk). */
    fun offlineZipFlow(): Flow<List<DownloadEntity>> =
        downloads.doneFlow().map { list ->
            list.filter { it.fileName.endsWith(".zip", ignoreCase = true) }
        }

    fun dirFor(url: String): File = File(File(appContext.filesDir, "offline"), keyFor(url))

    /** Restore a completed extraction and reuse its tree for an unchanged source ZIP. */
    suspend fun loadTree(url: String): OfflineRepoTree? {
        val entity = downloads.get(url) ?: return null
        if (entity.status != "DONE") return null
        return storage.loadTree(File(entity.localPath), dirFor(url))
    }

    /** Decoded text of an extracted file, or null for binary / oversized files. */
    suspend fun readText(root: File, path: String): String? = storage.readText(root, path)
}
