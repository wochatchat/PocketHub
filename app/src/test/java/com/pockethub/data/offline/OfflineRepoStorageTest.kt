package com.pockethub.data.offline

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfflineRepoStorageTest {
    @Test
    fun `unchanged archive reuses the exact tree without scanning again`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "repo.zip", mapOf("repo/src/code.kt" to "first"))
            val destination = File(root, "extracted")
            var firstChecks = 0
            val first = storage.loadTree(source, destination) { firstChecks++ }
            var secondChecks = 0
            val second = storage.loadTree(source, destination) { secondChecks++ }
            assertSame(first, second)
            assertSame(first.entries, second.entries)
            assertEquals(File(destination, "repo"), first.root)
            assertEquals(setOf("src", "src/code.kt"), first.entries.map { it.path }.toSet())
            assertEquals(5L, first.entries.single { it.type == "blob" }.size)
            assertTrue("cached visit must not walk the tree", secondChecks < firstChecks)
            assertEquals("first", storage.readText(second.root, "src/code.kt"))
        }
    }

    @Test
    fun `empty archive is complete cacheable and hides the marker`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "empty.zip", emptyMap())
            val destination = File(root, "extracted")
            val first = storage.loadTree(source, destination)
            assertTrue(first.entries.isEmpty())
            assertSame(first, storage.loadTree(source, destination))
            assertTrue(destination.listFiles().orEmpty().isEmpty())
            assertTrue(marker(destination).isFile)
        }
    }

    @Test
    fun `replacement source path size and timestamp each invalidate the tree`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "repo.zip", mapOf("repo/old.txt" to "old"))
            val destination = File(root, "extracted")
            val first = storage.loadTree(source, destination)
            val replacement = zip(root, "new.zip", mapOf("repo/new.txt" to "newer content"))
            assertEquals(listOf("new.txt"), storage.loadTree(replacement, destination).entries.map { it.path })
            assertFalse(File(first.root, "old.txt").exists())
            val second = storage.loadTree(source, destination)
            assertEquals(listOf("old.txt"), second.entries.map { it.path })
            zip(root, "repo.zip", mapOf("repo/changed.txt" to "changed content of another length"))
            val third = storage.loadTree(source, destination)
            assertEquals(listOf("changed.txt"), third.entries.map { it.path })
            assertNotSame(second, third)
            assertTrue(source.setLastModified(source.lastModified() + 10_000))
            assertNotSame(third, storage.loadTree(source, destination))
        }
    }

    @Test
    fun `legacy marker partial files and removed roots require a fresh extraction`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "repo.zip", mapOf("repo/real.txt" to "real"))
            val destination = File(root, "extracted").apply { mkdirs() }
            File(destination, ".extracted").writeText("ok")
            File(destination, "partial.txt").writeText("partial")
            val first = storage.loadTree(source, destination)
            assertEquals(listOf("real.txt"), first.entries.map { it.path })
            assertFalse(File(destination, ".extracted").exists())
            assertFalse(File(destination, "partial.txt").exists())
            first.root.deleteRecursively()
            val restored = storage.loadTree(source, destination)
            assertEquals("real", storage.readText(restored.root, "real.txt"))
            assertNotSame(first, restored)
        }
    }

    @Test
    fun `corrupt archives are failures rather than completed empty repositories`() = runBlocking {
        fixture { root, storage ->
            val source = File(root, "repo.zip").apply { writeText("not a zip archive") }
            val destination = File(root, "extracted")
            expectFailure { storage.loadTree(source, destination) }
            assertFalse(marker(destination).exists())
            zip(root, "repo.zip", mapOf("readme.md" to "valid"))
            assertEquals(listOf("readme.md"), storage.loadTree(source, destination).entries.map { it.path })
        }
    }

    @Test
    fun `unsafe archive paths never escape and leave no complete marker`() = runBlocking {
        fixture { root, storage ->
            listOf("../escaped.txt", "/absolute.txt", "repo/../../escaped.txt", "..\\escaped.txt", "C:/escaped.txt").forEachIndexed { index, path ->
                val source = zip(root, "unsafe-$index.zip", mapOf(path to "unsafe"))
                val destination = File(root, "extracted-$index")
                expectFailure { storage.loadTree(source, destination) }
                assertFalse(marker(destination).exists())
            }
            assertFalse(File(root, "escaped.txt").exists())
        }
    }

    @Test
    fun `cancelled extraction propagates and partial files are replaced on retry`() = runBlocking {
        fixture { root, storage ->
            val content = "abcdefgh".repeat(50_000)
            val source = zip(root, "large.zip", mapOf("repo/large.txt" to content))
            val destination = File(root, "extracted")
            try {
                storage.loadTree(source, destination) {
                    val partial = File(destination, "repo/large.txt")
                    if (partial.length() in 1 until content.length.toLong()) throw CancellationException("left screen")
                }
                fail("Expected cancellation during copy")
            } catch (_: CancellationException) {
                assertFalse(marker(destination).exists())
            }
            val restored = storage.loadTree(source, destination)
            assertEquals(content, storage.readText(restored.root, "large.txt"))
        }
    }

    @Test
    fun `scan cancellation keeps complete extraction but never caches partial listing`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "repo.zip", (1..20).associate { "repo/src/$it.txt" to "$it" })
            val destination = File(root, "extracted")
            var scanChecks = 0
            try {
                storage.loadTree(source, destination) {
                    if (marker(destination).exists() && ++scanChecks == 5) throw CancellationException("cancel scan")
                }
                fail("Expected cancellation during scan")
            } catch (_: CancellationException) {
                assertTrue(marker(destination).exists())
            }
            val restored = storage.loadTree(source, destination)
            assertEquals(21, restored.entries.size)
            assertSame(restored, storage.loadTree(source, destination))
        }
    }

    @Test
    fun `concurrent visitors share a complete tree and cancelled visitor releases the lock`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "repo.zip", mapOf("repo/readme.md" to "body"))
            val destination = File(root, "extracted")
            val started = CompletableDeferred<Unit>()
            val release = java.util.concurrent.CountDownLatch(1)
            val cancelled = async(Dispatchers.IO) {
                storage.loadTree(source, destination) {
                    if (started.complete(Unit)) {
                        check(release.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    }
                }
            }
            try {
                withTimeout(5_000) { started.await() }
                cancelled.cancel()
            } finally {
                release.countDown()
                cancelled.cancelAndJoin()
            }
            val first = async(Dispatchers.IO) { storage.loadTree(source, destination) }
            val second = async(Dispatchers.IO) { storage.loadTree(source, destination) }
            assertSame(first.await(), second.await())
            assertEquals(listOf("readme.md"), first.await().entries.map { it.path })
        }
    }

    @Test
    fun `tree cache evicts least recently visited repository at eight entries`() = runBlocking {
        fixture { root, storage ->
            val source = zip(root, "repo.zip", mapOf("file.txt" to "body"))
            val destinations = (0..8).map { File(root, "repo-$it") }
            val first = storage.loadTree(source, destinations[0])
            val second = storage.loadTree(source, destinations[1])
            (2..7).forEach { storage.loadTree(source, destinations[it]) }
            assertSame(first, storage.loadTree(source, destinations[0]))
            storage.loadTree(source, destinations[8])
            assertSame(first, storage.loadTree(source, destinations[0]))
            assertNotSame(second, storage.loadTree(source, destinations[1]))
        }
    }

    @Test
    fun `text reading preserves UTF8 and rejects binary oversized missing and escaped paths`() = runBlocking {
        fixture { root, storage ->
            val files = File(root, "files").apply { mkdirs() }
            File(files, "utf8.txt").writeText("中文 😀\nsecond line")
            File(files, "binary.bin").writeBytes(byteArrayOf(1, 2, 0, 3))
            File(files, "large.txt").writeText("a".repeat(1024 * 1024 + 1))
            File(root, "secret.txt").writeText("outside")
            assertEquals("中文 😀\nsecond line", storage.readText(files, "utf8.txt"))
            assertNull(storage.readText(files, "binary.bin"))
            assertNull(storage.readText(files, "large.txt"))
            assertNull(storage.readText(files, "missing.txt"))
            assertNull(storage.readText(files, "../secret.txt"))
            File(files, "limit.txt").writeText("x".repeat(1024 * 1024))
            assertEquals(1024 * 1024, storage.readText(files, "limit.txt")?.length)
        }
    }

    private suspend fun fixture(block: suspend (File, OfflineRepoStorage) -> Unit) {
        val root = Files.createTempDirectory("offline-repo").toFile()
        try {
            block(root, OfflineRepoStorage())
        } finally {
            root.deleteRecursively()
        }
    }

    private suspend fun expectFailure(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected invalid ZIP failure")
        } catch (_: IOException) {
            // The caller can retry after replacing the archive.
        }
    }

    private fun marker(directory: File) = File(directory.parentFile, ".${directory.name}.pockethub-offline-complete")

    private fun zip(root: File, name: String, entries: Map<String, String>): File = File(root, name).apply {
        ZipOutputStream(outputStream()).use { output ->
            entries.forEach { (path, value) ->
                output.putNextEntry(ZipEntry(path))
                output.write(value.toByteArray())
                output.closeEntry()
            }
        }
    }
}
