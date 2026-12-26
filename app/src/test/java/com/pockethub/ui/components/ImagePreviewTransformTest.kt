package com.pockethub.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePreviewTransformTest {
    @Test
    fun `fit landscape image cannot pan vertically at double zoom`() {
        val bounds = imagePanBounds(IntSize(1_000, 1_000), IntSize(2_000, 1_000), 2f)
        assertEquals(500f, bounds.x, 0.01f)
        assertEquals(0f, bounds.y, 0.01f)
    }

    @Test
    fun `fit portrait image cannot pan horizontally at double zoom`() {
        val bounds = imagePanBounds(IntSize(1_000, 1_000), IntSize(1_000, 2_000), 2f)
        assertEquals(0f, bounds.x, 0.01f)
        assertEquals(500f, bounds.y, 0.01f)
    }

    @Test
    fun `pinch includes centroid shift and two finger pan`() {
        val transformed = transformImage(
            currentScale = 1f,
            currentOffset = Offset.Zero,
            zoomChange = 2f,
            previousCentroid = Offset(600f, 500f),
            panChange = Offset(10f, 20f),
            container = IntSize(1_000, 1_000),
            image = IntSize(1_000, 1_000),
        )
        assertEquals(2f, transformed.scale, 0.001f)
        assertEquals(-90f, transformed.offset.x, 0.01f)
        assertEquals(20f, transformed.offset.y, 0.01f)
    }

    @Test
    fun `pinch cannot pan a fit dimension into blank space`() {
        val transformed = transformImage(
            currentScale = 1f,
            currentOffset = Offset.Zero,
            zoomChange = 2f,
            previousCentroid = Offset(500f, 500f),
            panChange = Offset(0f, 100f),
            container = IntSize(1_000, 1_000),
            image = IntSize(2_000, 1_000),
        )
        assertEquals(0f, transformed.offset.y, 0.01f)
    }

    @Test
    fun `zoom limits use actual applied scale and return to centered fit`() {
        val container = IntSize(1_000, 1_000)
        val enlarged = transformImage(
            5f, Offset.Zero, 10f, Offset(600f, 500f), Offset.Zero, container, container,
        )
        assertEquals(6f, enlarged.scale, 0.001f)
        assertEquals(-20f, enlarged.offset.x, 0.01f)
        val fitted = transformImage(
            enlarged.scale, enlarged.offset, 0.01f, Offset(600f, 500f),
            Offset(100f, 100f), container, container,
        )
        assertEquals(1f, fitted.scale, 0.001f)
        assertEquals(0f, fitted.offset.x, 0.001f)
        assertEquals(0f, fitted.offset.y, 0.001f)
    }

    @Test
    fun `pan stays clamped within scaled fit image`() {
        val offset = panImage(
            offset = Offset.Zero,
            delta = Offset(-10_000f, 10_000f),
            container = IntSize(1_000, 1_000),
            image = IntSize(2_000, 1_000),
            scale = 2f,
        )
        assertEquals(-500f, offset.x, 0.01f)
        assertEquals(0f, offset.y, 0.01f)
        assertTrue(imagePanBounds(IntSize.Zero, IntSize(1, 1), 2f) == Offset.Zero)
    }
}
