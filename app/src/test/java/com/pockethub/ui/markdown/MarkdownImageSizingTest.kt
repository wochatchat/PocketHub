package com.pockethub.ui.markdown

import org.junit.Assert.*
import org.junit.Test

class MarkdownImageSizingTest {
    @Test
    fun `oversized HTML hints shrink both axes together`() {
        val size = fitMarkdownImage(4000f, 2000f, 360f, 420f)
        assertEquals(360f, size.width, 0.01f)
        assertEquals(180f, size.height, 0.01f)
        val portrait = fitMarkdownImage(256f, 2048f, 360f, 420f)
        assertEquals(52.5f, portrait.width, 0.01f)
        assertEquals(420f, portrait.height, 0.01f)
    }

    @Test
    fun `narrow table cells and quotes preserve image aspect ratio`() {
        val size = fitMarkdownImage(320f, 240f, 76f, Float.POSITIVE_INFINITY)
        assertEquals(76f, size.width, 0.01f)
        assertEquals(57f, size.height, 0.01f)
        val badge = fitMarkdownImage(122f, 20f, 360f, 420f)
        assertEquals(122f, badge.width, 0f)
        assertEquals(20f, badge.height, 0f)
    }

    @Test
    fun `decode pixel budget remains finite across density and pathological hints`() {
        for (density in listOf(1f, 2f, 3.5f, 6f)) {
            for ((width, height) in listOf(9600f to 7249f, 1f to 100_000f, 100_000f to 1f, Float.NaN to Float.POSITIVE_INFINITY)) {
                val size = markdownImageDecodeSize(width, height, density)
                assertTrue(size.width in 1..1536)
                assertTrue(size.height in 1..1536)
                assertTrue(size.width.toLong() * size.height * 4 <= 1536L * 1536 * 4)
            }
        }
    }
}
