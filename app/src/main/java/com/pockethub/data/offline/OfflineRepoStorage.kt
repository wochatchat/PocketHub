package com.pockethub.data.offline

import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/** One completed extraction and its immutable file listing. */
data class OfflineRepoTree(val root: File, val entries: List<GitHubApi.GitTreeEntry>)

/** Local IO shared by offline screens; the manager owns one instance for the app. */
internal class OfflineRepoStorage(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private data class CachedTree(
        val fingerprint: String,
        val tree: OfflineRepoTree,
        val directoryModified: Long,
        val rootModified: Long,
    )

    // Serialize restore/scan so simultaneous visits never observe a partial tree.
    private val mutex = Mutex()
    private val trees = LinkedHashMap<String, CachedTree>(16, 0.75f, true)
    private var cachedEntries = 0

    suspend fun loadTree(
        zip: File,
        directory: File,
        checkActive: () -> Unit = {},
    ): OfflineRepoTree = withContext(ioDispatcher) {
        mutex.withLock {
            val context = currentCoroutineContext()
            val check = { context.ensureActive(); checkActive() }
            check()
            if (!zip.isFile) throw IOException("Offline archive is missing")
            val destination = directory.canonicalFile
            val key = destination.path
            val fingerprint = sourceFingerprint(zip)
            val marker = completionMarker(destination)
            val cached = trees[key]
            val complete = destination.isDirectory && marker.isFile &&
                marker.length() <= 16_384 && marker.readText() == fingerprint &&
                (cached == null || (cached.tree.root.isDirectory &&
                    cached.directoryModified == destination.lastModified() &&
                    cached.rootModified == cached.tree.root.lastModified()))
            if (!complete) {
                removeCached(key)
                if (marker.exists() && !marker.delete()) throw IOException("Cannot clear offline completion marker")
                clearDirectory(destination, check)
                try {
                    extract(zip, destination, check)
                    check()
                    if (sourceFingerprint(zip) != fingerprint) throw IOException("Offline archive changed during extraction")
                    marker.writeText(fingerprint)
                } catch (error: Exception) {
                    // Partial files can be cleared on retry; they must never look complete.
                    marker.delete()
                    throw error
                }
            }
            check()
            trees[key]?.let { cached ->
                if (cached.fingerprint == fingerprint && cached.tree.root.isDirectory &&
                    cached.directoryModified == destination.lastModified() &&
                    cached.rootModified == cached.tree.root.lastModified()
                ) return@withLock cached.tree
                removeCached(key)
            }
            val children = destination.listFiles() ?: throw IOException("Cannot list offline repository")
            val root = children.singleOrNull()?.takeIf { it.isDirectory } ?: destination
            val entries = root.walkTopDown()
                .onEnter { check(); true }
                .onFail { _, error -> throw error }
                .filter { check(); it != root }
                .map { file ->
                    GitHubApi.GitTreeEntry(
                        path = file.relativeTo(root).path.replace(File.separatorChar, '/'),
                        type = if (file.isDirectory) "tree" else "blob",
                        size = if (file.isFile) file.length() else 0L,
                    )
                }.toList()
            check()
            if (sourceFingerprint(zip) != fingerprint) {
                marker.delete()
                throw IOException("Offline archive changed during scan")
            }
            val result = OfflineRepoTree(root, entries)
            // Empty repositories are cacheable too. Large trees still open, but do not
            // evict every small repository just to retain an oversized listing.
            if (entries.size <= MAX_CACHED_ENTRIES) {
                trees[key] = CachedTree(fingerprint, result, destination.lastModified(), root.lastModified())
                cachedEntries += entries.size
                while (trees.size > MAX_CACHED_REPOSITORIES || cachedEntries > MAX_CACHED_ENTRIES) {
                    removeCached(trees.keys.first())
                }
            }
            result
        }
    }

    private fun removeCached(key: String) {
        trees.remove(key)?.let { cachedEntries -= it.tree.entries.size }
    }

    private fun completionMarker(directory: File) =
        File(directory.parentFile, ".${directory.name}.pockethub-offline-complete")

    private fun sourceFingerprint(zip: File): String =
        "${zip.canonicalPath}\n${zip.length()}\n${zip.lastModified()}"

    private fun clearDirectory(directory: File, check: () -> Unit) {
        if (!directory.exists()) return
        directory.walkBottomUp().onEnter { check(); true }
            .onFail { _, error -> throw error }.forEach { file ->
                check()
                if (!file.delete()) throw IOException("Cannot clear offline extraction")
            }
    }

    private fun extract(zip: File, directory: File, check: () -> Unit) {
        // Validate the central directory: ZipInputStream alone accepts non-ZIP bytes
        // as an empty archive and would leave a misleading completion marker.
        val expectedEntries = ZipFile(zip).use { it.size() }
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create offline extraction directory")
        val prefix = directory.canonicalPath + File.separator
        val buffer = ByteArray(64 * 1024)
        var count = 0
        var totalBytes = 0L
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                check()
                if (++count > MAX_EXTRACTED_ENTRIES) throw IOException("Offline archive has too many entries")
                val name = entry.name.replace('\\', '/')
                if (name.startsWith('/') || name.split('/').any { it == ".." || ':' in it }) {
                    throw IOException("Unsafe path in offline archive")
                }
                val output = File(directory, name).canonicalFile
                if (!output.path.startsWith(prefix)) throw IOException("Offline archive entry escapes destination")
                if (entry.isDirectory) {
                    if (!output.isDirectory && !output.mkdirs()) throw IOException("Cannot create offline directory")
                } else {
                    val parent = output.parentFile ?: throw IOException("Missing offline file parent")
                    if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create offline file parent")
                    var fileBytes = 0L
                    output.outputStream().use { target ->
                        while (true) {
                            check()
                            val size = input.read(buffer)
                            if (size < 0) break
                            fileBytes += size
                            totalBytes += size
                            if (fileBytes > MAX_FILE_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                throw IOException("Offline archive expands too large")
                            }
                            target.write(buffer, 0, size)
                        }
                    }
                }
                input.closeEntry()
                check()
                entry = input.nextEntry
            }
        }
        if (count != expectedEntries) throw IOException("Incomplete offline archive")
    }

    /** Read in bounded chunks so switching files can interrupt both IO and allocation. */
    suspend fun readText(root: File, path: String): String? = withContext(ioDispatcher) {
        mutex.withLock {
            val context = currentCoroutineContext()
            context.ensureActive()
            val file = File(root, path).canonicalFile
            if (!file.path.startsWith(root.canonicalPath + File.separator) ||
                !file.isFile || file.length() > MAX_TEXT_BYTES
            ) return@withLock null
            val buffer = ByteArray(64 * 1024)
            val bytes = ByteArrayOutputStream()
            file.inputStream().use { input ->
                while (true) {
                    context.ensureActive()
                    val size = input.read(buffer)
                    if (size < 0) break
                    if (bytes.size() + size > MAX_TEXT_BYTES) return@withLock null
                    bytes.write(buffer, 0, size)
                }
            }
            context.ensureActive()
            val content = bytes.toByteArray()
            for (index in 0 until minOf(8192, content.size)) {
                if (content[index] == 0.toByte()) return@withLock null
            }
            String(content, Charsets.UTF_8)
        }
    }

    private companion object {
        const val MAX_CACHED_REPOSITORIES = 8
        const val MAX_CACHED_ENTRIES = 100_000
        const val MAX_EXTRACTED_ENTRIES = 100_000
        const val MAX_FILE_BYTES = 1024L * 1024 * 1024
        const val MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024
        const val MAX_TEXT_BYTES = 1024 * 1024
    }
}
