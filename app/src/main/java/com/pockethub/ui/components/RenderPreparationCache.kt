package com.pockethub.ui.components

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Process-local, weighted LRU for immutable render data. Work belongs to its first caller. */
internal class RenderPreparationCache<K : Any, V : Any>(
    private val maxEntries: Int,
    private val maxWeight: Long,
    private val weightOf: (K, V) -> Long,
) {
    private data class Entry<V>(val value: V, val weight: Long)

    private val mutex = Mutex()
    private val entries = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)
    private val pending = mutableMapOf<K, CompletableDeferred<V>>()
    private var weight = 0L

    init {
        require(maxEntries > 0 && maxWeight > 0)
    }

    suspend fun getOrPrepare(key: K, prepare: suspend () -> V): V {
        while (true) {
            currentCoroutineContext().ensureActive()
            var ownsWork = false
            val result = mutex.withLock {
                entries[key]?.let { return it.value }
                pending[key] ?: CompletableDeferred<V>().also {
                    pending[key] = it
                    ownsWork = true
                }
            }
            if (!ownsWork) {
                try {
                    return result.await()
                } catch (cancelled: CancellationException) {
                    // A departing page may own shared work. An active waiter retries;
                    // cancelling a waiter must never cancel the owner's computation.
                    currentCoroutineContext().ensureActive()
                    continue
                }
            }

            try {
                val value = prepare()
                currentCoroutineContext().ensureActive()
                val entryWeight = weightOf(key, value).coerceAtLeast(1L)
                mutex.withLock {
                    currentCoroutineContext().ensureActive()
                    if (entryWeight <= maxWeight) {
                        entries[key] = Entry(value, entryWeight)
                        weight += entryWeight
                        val iterator = entries.entries.iterator()
                        while (entries.size > maxEntries || weight > maxWeight) {
                            weight -= iterator.next().value.weight
                            iterator.remove()
                        }
                    }
                    pending.remove(key)
                }
                result.complete(value)
                return value
            } catch (error: Throwable) {
                withContext(NonCancellable) {
                    mutex.withLock { pending.remove(key) }
                    result.completeExceptionally(error)
                }
                throw error
            }
        }
    }
}
