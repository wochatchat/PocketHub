package com.pockethub.data.download

import com.pockethub.data.local.DownloadEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.IOException
import java.io.InputStream
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

class DownloadProgressTest {
    @Test
    fun `intermediate progress is limited by monotonic time`() = runBlocking {
        var elapsed = 10_000L
        var wallClock = 100L
        val writes = mutableListOf<DownloadEntity>()
        val progress = DownloadProgress(
            entity = DownloadEntity(url = "u", sizeBytes = 1_000_000),
            elapsedMs = { elapsed },
            wallClockMs = { wallClock },
            save = { writes += it },
        )

        progress.start(0, 1_000_000)
        elapsed += 100
        progress.advance(100_000)
        elapsed += 299
        progress.advance(200_000)
        assertEquals(1, writes.size)

        elapsed += 1
        wallClock = 500
        progress.advance(300_000)
        progress.advance(400_000)
        assertEquals(2, writes.size)
        assertEquals(300_000L, writes.last().downloadedBytes)
        assertEquals(30, writes.last().progressPct)
        assertEquals(500L, writes.last().updatedAt)
    }

    @Test
    fun `completion immediately saves actual bytes even for unknown length`() = runBlocking {
        val writes = mutableListOf<DownloadEntity>()
        val progress = DownloadProgress(
            entity = DownloadEntity(url = "unknown"),
            elapsedMs = { 0L },
            save = { writes += it },
        )
        progress.start(0, 0)
        val done = progress.complete(8192)
        assertEquals(2, writes.size)
        assertEquals(8192L, done.sizeBytes)
        assertEquals(8192L, done.downloadedBytes)
        assertEquals(100, done.progressPct)
        assertEquals("DONE", done.status)
    }

    @Test
    fun `failure immediately saves bytes newer than the last report and preserves response size`() = runBlocking {
        val writes = mutableListOf<DownloadEntity>()
        val progress = DownloadProgress(
            entity = DownloadEntity(url = "failure", sizeBytes = 10),
            elapsedMs = { 0L },
            save = { writes += it },
        )
        progress.start(1000, 10_000)
        progress.advance(2000)
        val failed = progress.fail(2500, "network")
        assertEquals(2, writes.size)
        assertEquals("FAILED", failed.status)
        assertEquals(2500L, failed.downloadedBytes)
        assertEquals(10_000L, failed.sizeBytes)
        assertEquals(25, failed.progressPct)
        assertEquals("network", failed.errorMsg)
    }

    @Test
    fun `100 MiB in one second has two intermediate writes with no duplicate bytes`() = runBlocking {
        var elapsed = 0L
        val writes = mutableListOf<DownloadEntity>()
        val progress = DownloadProgress(
            entity = DownloadEntity(url = "fast"),
            elapsedMs = { elapsed },
            save = { writes += it },
        )
        progress.start(0, 100L * 1024 * 1024)
        repeat(1000) { index ->
            elapsed++
            progress.advance((index + 1) * 100L * 1024 * 1024 / 1000)
        }
        assertEquals(3, writes.size) // Start, 400 ms, 800 ms.
        elapsed += 1000
        progress.advance(writes.last().downloadedBytes)
        assertEquals(3, writes.size)
        progress.complete(100L * 1024 * 1024)
        assertEquals(4, writes.size)
        assertEquals(100L * 1024 * 1024, writes.last().downloadedBytes)
    }

    @Test
    fun `cancelled stream read aborts the part file writer`() = runBlocking<Unit> {
        val root = Files.createTempDirectory("download-cancel").toFile()
        val part = File(root, "file.part")
        val reads = java.util.concurrent.atomic.AtomicInteger()
        val cancellation = Job()
        val input = object : InputStream() {
            override fun read(): Int = throw UnsupportedOperationException()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                if (reads.incrementAndGet() == 1) {
                    buffer[offset] = 65
                    1
                } else {
                    cancellation.cancel()
                    buffer[offset] = 66
                    1
                }
        }
        val progress = DownloadProgress(DownloadEntity(url = "cancel")) { }
        val worker = launch(cancellation) {
            copyDownloadBody(input, part, false, 0, 0, progress)
        }
        worker.join()
        assertTrue(worker.isCancelled)
        assertEquals("A", part.readText())
        root.deleteRecursively()
    }

    @Test
    fun `short body remains a part file for resume`() = runBlocking {
        val root = Files.createTempDirectory("download-short").toFile()
        try {
            val part = File(root, "file.part")
            val progress = DownloadProgress(DownloadEntity(url = "short")) { }
            val failure = try {
                copyDownloadBody(ByteArrayInputStream("abc".toByteArray()), part, false, 0, 10, progress)
                null
            } catch (error: IOException) {
                error
            }
            assertEquals("Truncated download: 3/10", failure?.message)
            assertEquals("abc", part.readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `resumed copy appends to part and reports cumulative bytes`() = runBlocking {
        val root = Files.createTempDirectory("download-resume").toFile()
        try {
            val part = File(root, "file.part").apply { writeText("abcd") }
            val writes = mutableListOf<DownloadEntity>()
            val progress = DownloadProgress(
                DownloadEntity(url = "u"), elapsedMs = { 1_000L }, save = { writes += it },
            )
            val written = copyDownloadBody(
                input = ByteArrayInputStream("efgh".toByteArray()),
                part = part,
                resume = true,
                alreadyBytes = 4,
                totalBytes = 8,
                progress = progress,
            )

            assertEquals(8L, written)
            assertEquals("abcdefgh", part.readText())
            assertTrue(writes.all { it.downloadedBytes <= written })
        } finally {
            root.deleteRecursively()
        }
    }
}
