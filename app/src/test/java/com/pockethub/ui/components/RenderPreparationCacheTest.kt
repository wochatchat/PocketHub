package com.pockethub.ui.components

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RenderPreparationCacheTest {
    @Test
    fun `same key shares work and completed immutable value`() = runTest {
        val cache = RenderPreparationCache<String, Any>(4, 100) { _, _ -> 1 }
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val first = async { cache.getOrPrepare("a") { calls++; gate.await(); Any() } }
        runCurrent()
        val second = async { cache.getOrPrepare("a") { calls++; Any() } }
        runCurrent()
        assertEquals(1, calls)
        gate.complete(Unit)
        assertSame(first.await(), second.await())
        assertSame(first.await(), cache.getOrPrepare("a") { error("cache miss") })
    }

    @Test
    fun `cancelling waiter leaves owner running`() = runTest {
        val cache = RenderPreparationCache<String, Any>(4, 100) { _, _ -> 1 }
        val gate = CompletableDeferred<Unit>()
        val owner = async { cache.getOrPrepare("a") { gate.await(); Any() } }
        runCurrent()
        val waiter = launch { cache.getOrPrepare("a") { error("duplicate") } }
        runCurrent()
        waiter.cancelAndJoin()
        assertTrue(owner.isActive)
        gate.complete(Unit)
        assertSame(owner.await(), cache.getOrPrepare("a") { error("cache miss") })
    }

    @Test
    fun `active waiter retries when owning page leaves`() = runTest {
        val cache = RenderPreparationCache<String, Any>(4, 100) { _, _ -> 1 }
        val owner = launch { cache.getOrPrepare("a") { awaitCancellation() } }
        runCurrent()
        var calls = 0
        val waiter = async { cache.getOrPrepare("a") { calls++; Any() } }
        runCurrent()
        assertEquals(0, calls)
        owner.cancelAndJoin()
        val value = waiter.await()
        assertEquals(1, calls)
        assertSame(value, cache.getOrPrepare("a") { error("cache miss") })
    }

    @Test
    fun `late uncancellable result from cancelled owner never enters cache`() = runTest {
        val cache = RenderPreparationCache<String, Any>(4, 100) { _, _ -> 1 }
        val gate = CompletableDeferred<Unit>()
        val owner = launch {
            cache.getOrPrepare("a") { withContext(NonCancellable) { gate.await() }; Any() }
        }
        runCurrent()
        val replacement = Any()
        val waiter = async { cache.getOrPrepare("a") { replacement } }
        runCurrent()
        owner.cancel()
        gate.complete(Unit)
        owner.join()
        assertSame(replacement, waiter.await())
        assertSame(replacement, cache.getOrPrepare("a") { error("cache miss") })
    }

    @Test
    fun `failed preparation is retried and does not cache an error`() = runTest {
        val cache = RenderPreparationCache<String, Any>(4, 100) { _, _ -> 1 }
        try {
            cache.getOrPrepare("a") { throw IllegalArgumentException("bad input") }
            fail("expected failure")
        } catch (expected: IllegalArgumentException) {
            assertEquals("bad input", expected.message)
        }
        val value = cache.getOrPrepare("a") { Any() }
        assertSame(value, cache.getOrPrepare("a") { error("cache miss") })
    }

    @Test
    fun `entry count uses access order for eviction`() = runTest {
        val cache = RenderPreparationCache<String, Any>(2, 100) { _, _ -> 1 }
        val a = cache.getOrPrepare("a") { Any() }
        cache.getOrPrepare("b") { Any() }
        assertSame(a, cache.getOrPrepare("a") { error("cache miss") })
        cache.getOrPrepare("c") { Any() }
        assertSame(a, cache.getOrPrepare("a") { error("cache miss") })
        var recomputed = false
        cache.getOrPrepare("b") { recomputed = true; Any() }
        assertTrue(recomputed)
    }

    @Test
    fun `weight budget evicts older values and skips oversized value`() = runTest {
        val cache = RenderPreparationCache<String, String>(10, 5) { _, value -> value.length.toLong() }
        cache.getOrPrepare("a") { "123" }
        cache.getOrPrepare("b") { "456" }
        assertEquals("new", cache.getOrPrepare("a") { "new" })
        cache.getOrPrepare("large") { "123456" }
        assertEquals("new", cache.getOrPrepare("a") { error("oversized value evicted a") })
        assertEquals("retry", cache.getOrPrepare("large") { "retry" })
    }

    @Test
    fun `different keys prepare independently`() = runTest {
        val cache = RenderPreparationCache<String, String>(4, 100) { _, _ -> 1 }
        val owner = launch { cache.getOrPrepare("a") { awaitCancellation() } }
        runCurrent()
        assertEquals("ready", cache.getOrPrepare("b") { "ready" })
        owner.cancelAndJoin()
    }
}
