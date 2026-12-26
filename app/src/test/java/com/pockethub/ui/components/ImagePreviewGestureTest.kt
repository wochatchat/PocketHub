package com.pockethub.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePreviewGestureTest {
    private val gesture = ImagePreviewGesture()

    @Test
    fun `fit horizontal drag is not owned by image and is not a tap`() {
        gesture.start(zoomed = false, slop = 10f)
        assertEquals(Offset.Zero, gesture.panToApply(1, Offset(20f, 0f)))
        assertFalse(gesture.ownsGesture)
        assertFalse(gesture.isTap)
    }

    @Test
    fun `zoomed drag waits for slop and applies only excess distance once`() {
        gesture.start(zoomed = true, slop = 10f)
        assertEquals(Offset.Zero, gesture.panToApply(1, Offset(6f, 0f)))
        assertTrue(gesture.isTap)
        val excess = gesture.panToApply(1, Offset(6f, 0f))
        assertEquals(2f, excess.x, 0.001f)
        assertEquals(0f, excess.y, 0.001f)
        assertTrue(gesture.ownsGesture)
        assertFalse(gesture.isTap)
        assertEquals(Offset(4f, 0f), gesture.panToApply(1, Offset(4f, 0f)))
    }

    @Test
    fun `stationary second finger owns gesture and suppresses tap`() {
        gesture.start(zoomed = false, slop = 10f)
        assertEquals(Offset.Zero, gesture.panToApply(2, Offset.Zero))
        assertTrue(gesture.ownsGesture)
        assertFalse(gesture.isTap)
    }

    @Test
    fun `pinch retains ownership after one finger remains even at fit scale`() {
        gesture.start(zoomed = false, slop = 10f)
        gesture.panToApply(2, Offset.Zero)
        assertEquals(Offset(20f, 0f), gesture.panToApply(1, Offset(20f, 0f)))
        assertTrue(gesture.ownsGesture)
        assertEquals(Offset.Zero, gesture.panToApply(0, Offset.Zero))
        assertFalse(gesture.isTap)
    }

    @Test
    fun `all fingers lifted permits a new fit drag for pager`() {
        gesture.start(zoomed = true, slop = 10f)
        gesture.panToApply(2, Offset.Zero)
        gesture.start(zoomed = false, slop = 10f)
        assertFalse(gesture.ownsGesture)
        assertTrue(gesture.isTap)
        gesture.panToApply(1, Offset(20f, 0f))
        assertFalse(gesture.ownsGesture)
    }

    @Test
    fun `second finger cannot steal an ongoing pager swipe`() {
        gesture.start(zoomed = false, slop = 10f)
        gesture.panToApply(1, Offset(20f, 0f))
        gesture.pagerConsumedMovement()
        assertEquals(Offset.Zero, gesture.panToApply(2, Offset(30f, 0f)))
        assertTrue(gesture.pagerOwnsGesture)
        assertFalse(gesture.ownsGesture)
        assertFalse(gesture.isTap)
        gesture.start(zoomed = false, slop = 10f)
        gesture.panToApply(2, Offset.Zero)
        assertTrue(gesture.ownsGesture)
        assertFalse(gesture.pagerOwnsGesture)
    }

    @Test
    fun `canceled second tap cannot invoke pending first tap exit`() {
        gesture.start(zoomed = false, slop = 10f)
        gesture.pagerConsumedMovement()
        assertFalse(gesture.isTap)
        gesture.panToApply(1, Offset.Zero)
        assertFalse(gesture.isTap)
    }
}
