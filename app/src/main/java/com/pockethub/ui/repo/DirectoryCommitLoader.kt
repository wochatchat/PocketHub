package com.pockethub.ui.repo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Main-thread owner of visible-path reads, including cancellation and batched publication. */
internal class DirectoryCommitLoader(
    private val scope: CoroutineScope,
    private val fetch: suspend (Key, String) -> CodeBrowserViewModel.LastCommit?,
    private val publish: (Key, Map<String, CodeBrowserViewModel.LastCommit>) -> Unit,
) {
    data class Key(val owner: String, val repo: String, val ref: String?, val directory: String)
    private data class CacheKey(val owner: String, val repo: String, val ref: String?, val path: String)

    private var key: Key? = null
    private var generation = 0L
    private var requests = 0
    private var allowed = emptySet<String>()
    private val attempted = mutableSetOf<String>()
    private val jobs = mutableMapOf<String, Job>()
    private val semaphore = Semaphore(5)
    private val cache = LinkedHashMap<CacheKey, CodeBrowserViewModel.LastCommit?>(128, 0.75f, true)
    private val loaded = mutableMapOf<String, CodeBrowserViewModel.LastCommit>()
    private var flushJob: Job? = null

    fun reset(next: Key? = null, paths: List<String> = emptyList()) {
        generation++
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        flushJob?.cancel()
        flushJob = null
        key = next
        allowed = paths.toSet()
        attempted.clear()
        requests = 0
        loaded.clear()
        if (next != null) {
            paths.forEach { path -> cache[cacheKey(next, path)]?.let { loaded[path] = it } }
            publish(next, loaded.toMap())
        }
    }

    fun clearCache() {
        reset()
        cache.clear()
    }

    fun show(paths: List<String>) {
        val requestKey = key ?: return
        val visible = paths.filterTo(linkedSetOf()) { it in allowed }
        // Cancel both queued and active reads as rows leave the viewport.
        jobs.keys.filter { it !in visible }.forEach { path ->
            attempted.remove(path)
            jobs.remove(path)?.cancel()
        }
        val version = generation
        visible.forEach { path ->
            if (path in jobs || path in attempted || cache.containsKey(cacheKey(requestKey, path))) return@forEach
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    semaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        if (version != generation || requests >= MAX_FETCHES) return@withPermit
                        requests++
                        attempted.add(path)
                        val result = fetch(requestKey, path)
                        currentCoroutineContext().ensureActive()
                        if (version != generation || requestKey != key) return@withPermit
                        cache[cacheKey(requestKey, path)] = result
                        while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
                        if (result != null) {
                            loaded[path] = result
                            schedulePublish(requestKey, version)
                        }
                    }
                } catch (e: CancellationException) {
                    // A cancelled visible row can be requested again if it returns.
                    if (version == generation && jobs[path] === currentCoroutineContext()[Job]) attempted.remove(path)
                    throw e
                } catch (_: Exception) {
                    // Timestamps are optional; avoid retry loops on rate limits/offline.
                } finally {
                    val thisJob = currentCoroutineContext()[Job]
                    if (version == generation && jobs[path] === thisJob) jobs.remove(path)
                }
            }
            jobs[path] = job
            job.start()
        }
    }

    private fun schedulePublish(requestKey: Key, version: Long) {
        if (flushJob?.isActive == true) return
        flushJob = scope.launch {
            delay(100)
            if (version == generation && requestKey == key) publish(requestKey, loaded.toMap())
        }
    }

    private fun cacheKey(key: Key, path: String) = CacheKey(key.owner, key.repo, key.ref, path)

    private companion object {
        const val MAX_FETCHES = 60
        const val CACHE_SIZE = 2_000
    }
}
