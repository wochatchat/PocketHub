package com.pockethub.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleTranslateProtectTest {
    @Test
    fun `fenced code blocks are frozen as a single token and restored verbatim`() {
        val md = "Intro\n\n```kotlin\nval x = 1 // note\n```\n\nOutro"
        val protected = GoogleTranslate.protectMarkdown(md)
        assertEquals("Intro\n\nZXQKEEP0QXZ\n\nOutro", protected.text)
        assertEquals(md, protected.restore(protected.text))
    }

    @Test
    fun `table separators and destinations are frozen while labels stay translatable`() {
        val md = "| Name | Value |\n| --- | --- |\n| **x** | `y` |\n\nSee [docs](https://example.com/a_b \"T\") and <https://example.com>."
        val protected = GoogleTranslate.protectMarkdown(md)
        assertTrue(Regex("(?m)^ZXQKEEP\\d+QXZ$").containsMatchIn(protected.text)) // separator row frozen whole
        assertTrue(protected.text.contains("| Name | Value |"))
        assertTrue(protected.text.contains("](ZXQKEEP"))
        // Labels and heading text must remain visible to the translator.
        assertTrue(protected.text.contains("[docs]"))
        assertFalse(protected.text.contains("example.com/a_b"))
        assertEquals(md, protected.restore(protected.text))
    }

    @Test
    fun `inline code and html tags are frozen but their text content is not`() {
        val md = "Use `val x` in <img src=\"a.png\" width=\"20\"> and <h1>Title</h1>."
        val protected = GoogleTranslate.protectMarkdown(md)
        assertTrue(protected.text.contains("ZXQKEEP0QXZ in ZXQKEEP1QXZ and ZXQKEEP2QXZTitleZXQKEEP3QXZ."))
        assertEquals(md, protected.restore(protected.text))
    }

    @Test
    fun `restore tolerates case changes in tokens`() {
        val protected = GoogleTranslate.protectMarkdown("a `code` b")
        assertEquals("a `code` b", protected.restore(protected.text.lowercase()))
    }

    @Test
    fun `protect and restore round trip a real README`() {
        val md = javaClass.classLoader!!.getResourceAsStream("readme/screenshot-regressions/voicestudio/README.md")!!
            .bufferedReader().readText()
        val protected = GoogleTranslate.protectMarkdown(md)
        // Structure is hidden behind tokens, prose is not.
        assertTrue(Regex("ZXQKEEP\\d+QXZ").containsMatchIn(protected.text))
        assertEquals(md, protected.restore(protected.text))
        // The bulk of the prose still reaches the translator.
        assertTrue(protected.text.length > md.length * 0.6)
    }
}
