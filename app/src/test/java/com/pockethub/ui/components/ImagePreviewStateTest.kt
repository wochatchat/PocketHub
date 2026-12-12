package com.pockethub.ui.components

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImagePreviewStateTest {
    private fun imageState(): ImagePreviewState = ImagePreviewState().apply {
        updateContainer(IntSize(1_000, 1_000))
        updateImage(IntSize(1_000, 1_000))
    }

    private val frameClock = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(16)
            frameTime += 16_000_000L
            return onFrame(frameTime)
        }
        private var frameTime = 0L
    }

    @Test
    fun `zoom state always follows current transform`() {
        val state = imageState()
        assertFalse(state.isZoomed)
        state.applyTransform(2f, Offset(500f, 500f), Offset.Zero)
        assertTrue(state.isZoomed)
        state.applyTransform(0.5f, Offset(500f, 500f), Offset.Zero)
        assertFalse(state.isZoomed)
        assertEquals(ImageTransform(), state.transform)
    }

    @Test
    fun `new touch cancels unfinished animation before direct pan writes`() = runTest(frameClock) {
        val state = imageState()
        state.animateTo(this, 2f)
        runCurrent()
        advanceTimeBy(80)
        runCurrent()
        assertTrue(state.transform.scale > 1f)
        assertTrue(state.transform.scale < 2f)
        state.stopAnimation()
        state.pan(Offset(30f, 0f))
        val interrupted = state.transform
        advanceUntilIdle()
        assertEquals(interrupted, state.transform)
    }

    @Test
    fun `reset animates scale and offset together and finishes fitted`() = runTest(frameClock) {
        val state = imageState()
        state.applyTransform(2f, Offset(500f, 500f), Offset(250f, 100f))
        state.animateTo(this, 1f)
        advanceUntilIdle()
        assertEquals(ImageTransform(), state.transform)
        assertFalse(state.isZoomed)
    }

    @Test
    fun `viewport resize reclamps offset for new fit dimensions`() {
        val state = imageState()
        state.applyTransform(2f, Offset(500f, 500f), Offset(500f, 500f))
        state.updateContainer(IntSize(2_000, 1_000))
        assertEquals(0f, state.transform.offset.x, 0.01f)
        assertEquals(500f, state.transform.offset.y, 0.01f)
    }

    @Test
    fun `image loading failure cancels animation and resets transform`() = runTest(frameClock) {
        val state = imageState()
        state.animateTo(this, 2f)
        runCurrent()
        advanceTimeBy(80)
        state.clearImage()
        advanceUntilIdle()
        assertEquals(ImageTransform(), state.transform)
    }

    @Test
    fun `near fit pinch snaps to exact fit only after gesture ends`() {
        val state = imageState()
        state.applyTransform(1.01f, Offset(500f, 500f), Offset.Zero)
        assertTrue(state.isZoomed)
        state.finishGesture()
        assertEquals(ImageTransform(), state.transform)
    }

    @Test
    fun `distinct image pages do not share transforms`() {
        val first = imageState()
        val second = imageState()
        first.applyTransform(2f, Offset(500f, 500f), Offset.Zero)
        assertTrue(first.isZoomed)
        assertFalse(second.isZoomed)
    }
}
