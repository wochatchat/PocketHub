package com.pockethub.data.download

import com.pockethub.data.local.DownloadDao
import com.pockethub.data.local.DownloadEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

class DownloadManagerTest {
    @Test
    fun `resume uses part length rather than stale database progress`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/resume").toString()
            f.seed(url, "abcd", downloadedBytes = 1)
            f.server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes 4-7/8").setBody("efgh"))

            f.manager.retry(url)
            val done = f.awaitState(url, "DONE")

            assertEquals("bytes=4-", f.takeRequest().getHeader("Range"))
            assertEquals("abcdefgh", File(done.localPath).readText())
            assertEquals(8L, done.downloadedBytes)
            assertEquals(8L, done.sizeBytes)
            assertEquals(100, done.progressPct)
            assertTrue(f.dao.writes.any { it.status == "IN_PROGRESS" && it.downloadedBytes == 4L && it.sizeBytes == 8L })
        }
    }

    @Test
    fun `server ignoring range replaces old part instead of appending`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/ignored-range").toString()
            f.seed(url, "old part", downloadedBytes = 2)
            f.server.enqueue(MockResponse().setBody("replacement"))

            f.manager.retry(url)
            val done = f.awaitState(url, "DONE")

            assertEquals("bytes=8-", f.takeRequest().getHeader("Range"))
            assertEquals("replacement", File(done.localPath).readText())
            assertEquals(11L, done.downloadedBytes)
            assertTrue(f.dao.writes.any { it.status == "IN_PROGRESS" && it.downloadedBytes == 0L })
        }
    }

    @Test
    fun `416 discards stale part and retries once without range`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/stale").toString()
            f.seed(url, "old")
            f.server.enqueue(MockResponse().setResponseCode(416))
            f.server.enqueue(MockResponse().setBody("new"))

            f.manager.retry(url)
            val done = f.awaitState(url, "DONE")

            assertEquals("bytes=3-", f.takeRequest().getHeader("Range"))
            assertNull(f.takeRequest().getHeader("Range"))
            assertEquals("new", File(done.localPath).readText())
            assertEquals(2, f.server.requestCount)
        }
    }

    @Test
    fun `unknown response length completes with real size and callback entity`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/chunked").toString()
            val callback = CompletableDeferred<DownloadEntity>()
            f.manager.addCompletionListener { callback.complete(it) }
            f.server.enqueue(MockResponse().setChunkedBody("unknown length", 3))

            f.manager.enqueue(f.request(url))
            val done = f.awaitState(url, "DONE")
            val delivered = withTimeout(5_000) { callback.await() }

            assertEquals(14L, done.sizeBytes)
            assertEquals(14L, done.downloadedBytes)
            assertEquals(done, delivered)
            assertEquals("unknown length", File(done.localPath).readText())
            assertEquals(listOf("QUEUED", "IN_PROGRESS", "DONE"), f.dao.writes.map { it.status })
        }
    }

    @Test
    fun `HTTP failure immediately records actual part length for retry`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/missing").toString()
            f.seed(url, "partial", downloadedBytes = 2, sizeBytes = 50)
            f.server.enqueue(MockResponse().setResponseCode(404))

            f.manager.retry(url)
            val failed = f.awaitState(url, "FAILED")

            assertEquals(7L, failed.downloadedBytes)
            assertEquals(50L, failed.sizeBytes)
            assertEquals("HTTP 404", failed.errorMsg)
            assertEquals("partial", f.part.readText())
        }
    }

    @Test
    fun `restart from scratch removes part and clears stale progress`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/restart").toString()
            f.seed(url, "old bytes", downloadedBytes = 9, sizeBytes = 20)
            f.server.enqueue(MockResponse().setBody("fresh"))

            f.manager.retry(url, fromScratch = true)
            val done = f.awaitState(url, "DONE")

            assertNull(f.takeRequest().getHeader("Range"))
            assertEquals("fresh", File(done.localPath).readText())
            assertTrue(f.dao.writes.any { it.status == "QUEUED" && it.downloadedBytes == 0L && it.progressPct == 0 })
        }
    }

    @Test
    fun `mirror cancellation waits for writer and permits immediate reenqueue`() = runBlocking {
        fixture(resolveUrl = { server, _ -> server.url("/mirror").toString() }) { f ->
            val originalUrl = "https://github.com/owner/repo/releases/download/v1/file.bin"
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val writerCancelled = CompletableDeferred<Unit>()
            f.dao.beforeUpdate = { row ->
                if (row.status == "IN_PROGRESS") {
                    entered.complete(Unit)
                    try {
                        release.await()
                    } finally {
                        writerCancelled.complete(Unit)
                        withContext(NonCancellable) { release.await() }
                    }
                }
            }
            f.server.enqueue(MockResponse().setBody("old response"))
            f.manager.enqueue(f.request(originalUrl))
            withTimeout(5_000) { entered.await() }
            assertEquals("/mirror", f.takeRequest().path)

            val cancellation = async(start = CoroutineStart.UNDISPATCHED) { f.manager.cancel(originalUrl) }
            try {
                withTimeout(5_000) { writerCancelled.await() }
                assertFalse(cancellation.isCompleted)
            } finally {
                release.complete(Unit)
            }
            withTimeout(5_000) { cancellation.await() }
            assertNull(f.dao.byUrl(originalUrl))
            assertFalse(f.target.exists())
            assertFalse(f.part.exists())
            assertFalse(f.dao.writes.any { it.status == "DONE" || it.status == "FAILED" })

            f.dao.beforeUpdate = {}
            f.server.enqueue(MockResponse().setBody("fresh response"))
            f.manager.enqueue(f.request(originalUrl))
            val done = f.awaitState(originalUrl, "DONE")
            assertEquals("fresh response", File(done.localPath).readText())
            assertEquals(originalUrl, done.url)
            assertEquals(2, f.server.requestCount)
        }
    }

    @Test
    fun `cancellation interrupts a blocked HTTP response and drains the next row`() = runBlocking {
        fixture { f ->
            val stalled = f.server.url("/stalled").toString()
            val next = f.server.url("/next").toString()
            f.server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            f.server.enqueue(MockResponse().setBody("next response"))
            f.manager.enqueue(f.request(stalled))
            assertEquals("/stalled", f.takeRequest().path)
            f.manager.enqueue(f.request(next).copy(fileName = "next.bin"))

            withTimeout(5_000) { f.manager.cancel(stalled) }
            val done = f.awaitState(next, "DONE")

            assertNull(f.dao.byUrl(stalled))
            assertFalse(f.target.exists())
            assertFalse(f.part.exists())
            assertEquals("/next", f.takeRequest().path)
            assertEquals("next response", File(done.localPath).readText())
            assertFalse(f.dao.writes.any { it.url == stalled && it.status in listOf("DONE", "FAILED") })
        }
    }

    @Test
    fun `redirect keeps range while dropping initial authorization`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/redirect").toString()
            f.seed(url, "abcd")
            f.server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/target"))
            f.server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes 4-7/8").setBody("efgh"))

            f.manager.retry(url)
            val done = f.awaitState(url, "DONE")
            val initial = f.takeRequest()
            val redirected = f.takeRequest()

            assertEquals("bytes=4-", initial.getHeader("Range"))
            assertEquals("bytes=4-", redirected.getHeader("Range"))
            assertEquals("Bearer test-only", initial.getHeader("Authorization"))
            assertNull(redirected.getHeader("Authorization"))
            assertEquals("abcdefgh", File(done.localPath).readText())
        }
    }

    @Test
    fun `cancelling queued row prevents request while another transfer is active`() = runBlocking {
        fixture { f ->
            val first = f.server.url("/first").toString()
            val second = f.server.url("/second").toString()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            f.dao.beforeUpdate = { row ->
                if (row.url == first && row.status == "IN_PROGRESS") {
                    entered.complete(Unit)
                    release.await()
                }
            }
            f.server.enqueue(MockResponse().setBody("one"))
            f.manager.enqueue(f.request(first))
            withTimeout(5_000) { entered.await() }
            f.manager.enqueue(f.request(second).copy(fileName = "second.bin"))

            f.manager.cancel(second)
            release.complete(Unit)
            f.awaitState(first, "DONE")
            assertNull(f.dao.byUrl(second))
            assertEquals(1, f.server.requestCount)
        }
    }

    @Test
    fun `deleted row is not recreated by an active progress write`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/deleted").toString()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val updateFinished = CompletableDeferred<Unit>()
            f.dao.beforeUpdate = { row ->
                if (row.status == "IN_PROGRESS") {
                    entered.complete(Unit)
                    release.await()
                }
            }
            f.dao.afterUpdate = { _, count -> if (count == 0) updateFinished.complete(Unit) }
            f.server.enqueue(MockResponse().setBody("data"))
            f.manager.enqueue(f.request(url))
            withTimeout(5_000) { entered.await() }

            f.dao.deleteByUrl(url)
            release.complete(Unit)
            withTimeout(5_000) { updateFinished.await() }
            assertNull(f.dao.byUrl(url))
            assertFalse(f.target.exists())
            assertFalse(f.dao.writes.any { it.status == "DONE" })
        }
    }

    @Test
    fun `download restored after process exit resumes disk bytes`() = runBlocking {
        fixture { f ->
            val url = f.server.url("/restored").toString()
            f.stopManager()
            f.seed(url, "abcd", downloadedBytes = 1, status = "IN_PROGRESS")
            f.server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes 4-7/8").setBody("efgh"))
            f.restartManager()

            val done = f.awaitState(url, "DONE")
            assertEquals("bytes=4-", f.takeRequest().getHeader("Range"))
            assertEquals("abcdefgh", File(done.localPath).readText())
            assertEquals(8L, done.downloadedBytes)
        }
    }

    private suspend fun fixture(
        resolveUrl: (MockWebServer, String) -> String = { _, url -> url },
        block: suspend (Fixture) -> Unit,
    ) {
        val fixture = Fixture(resolveUrl)
        try {
            block(fixture)
        } finally {
            fixture.close()
        }
    }

    private class Fixture(private val resolveUrl: (MockWebServer, String) -> String) {
        val root = Files.createTempDirectory("download-manager").toFile()
        val server = MockWebServer().apply { start() }
        val dao = MemoryDownloadDao()
        private val client = OkHttpClient.Builder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer test-only").build())
        }.build()
        private var job = SupervisorJob()
        var manager = createManager()
            private set
        val target get() = File(root, "owner/repo/file.bin")
        val part get() = File(target.parentFile, "${target.name}.part")

        private fun createManager() = DownloadManager(
            client = client,
            dao = dao,
            rootDirectory = { root },
            resolveDownloadUrl = { url -> resolveUrl(server, url) },
            exportDownload = { _, _ -> },
            deleteExport = {},
            scope = CoroutineScope(job + Dispatchers.IO),
        )

        fun request(url: String) = DownloadManager.EnqueueRequest(
            url = url,
            fileName = "file.bin",
            contentType = "application/octet-stream",
            sizeBytes = 0,
            repoKey = "owner/repo",
        )

        suspend fun seed(
            url: String,
            body: String,
            downloadedBytes: Long = 0,
            sizeBytes: Long = 8,
            status: String = "FAILED",
        ) {
            part.parentFile!!.mkdirs()
            part.writeText(body)
            dao.upsert(DownloadEntity(
                url = url, fileName = "file.bin", repoKey = "owner/repo",
                localPath = target.absolutePath, status = status,
                sizeBytes = sizeBytes, downloadedBytes = downloadedBytes,
            ))
        }

        suspend fun awaitState(url: String, status: String): DownloadEntity = withTimeout(5_000) {
            dao.allFlow().first { rows -> rows.any { it.url == url && it.status == status } }
                .first { it.url == url }
        }

        fun takeRequest() = server.takeRequest(5, TimeUnit.SECONDS) ?: error("No HTTP request received")

        suspend fun stopManager() {
            job.cancelAndJoin()
        }

        suspend fun restartManager() {
            job.cancelAndJoin()
            job = SupervisorJob()
            manager = createManager()
        }

        suspend fun close() {
            job.cancelAndJoin()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
            server.shutdown()
            root.deleteRecursively()
        }
    }

    private class MemoryDownloadDao : DownloadDao {
        private val rows = MutableStateFlow<List<DownloadEntity>>(emptyList())
        private val mutex = Mutex()
        val writes = CopyOnWriteArrayList<DownloadEntity>()
        var beforeUpdate: suspend (DownloadEntity) -> Unit = {}
        var afterUpdate: (DownloadEntity, Int) -> Unit = { _, _ -> }

        override fun allFlow(): Flow<List<DownloadEntity>> = rows
        override fun flowByUrls(urls: List<String>) = rows.map { values -> values.filter { it.url in urls } }
        override fun flowByStates(states: List<String>) = rows.map { values ->
            values.filter { it.status in states }.sortedBy { it.createdAt }
        }
        override fun flowByState(state: String) = flowByStates(listOf(state))
        override suspend fun byUrl(url: String) = rows.value.firstOrNull { it.url == url }
        override suspend fun upsert(entity: DownloadEntity) {
            mutex.withLock {
                writes += entity
                rows.value = rows.value.filterNot { it.url == entity.url } + entity
            }
        }
        override suspend fun updateExisting(entity: DownloadEntity): Int {
            beforeUpdate(entity)
            val changed = mutex.withLock {
                if (rows.value.none { it.url == entity.url }) 0 else {
                    writes += entity
                    rows.value = rows.value.map { if (it.url == entity.url) entity else it }
                    1
                }
            }
            afterUpdate(entity, changed)
            return changed
        }
        override suspend fun deleteByUrl(url: String) {
            mutex.withLock { rows.value = rows.value.filterNot { it.url == url } }
        }
    }
}
