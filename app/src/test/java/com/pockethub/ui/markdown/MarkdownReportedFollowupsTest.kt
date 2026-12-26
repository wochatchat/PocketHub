package com.pockethub.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regressions from the 2026-12-20 device screenshots (OmniRoute / VoiceStudio). */
class MarkdownReportedFollowupsTest {
    @Test
    fun `img attributes may span lines and appear in any order`() {
        val source = """
            <table>
            <tr>
            <th>Tool</th>
            </tr>
            <tr>
            <td>
            <img
              width="2000"
              height="0"
              alt=""
              src="https://example.com/chart.png">
            </td>
            </tr>
            </table>
        """.trimIndent()

        val cleaned = cleanMarkdown(source)
        assertFalse("raw <img> leaked into the table", cleaned.contains("<img"))
        assertTrue(cleaned.contains("https://example.com/chart.png"))
    }

    @Test
    fun `img without src does not borrow the next tag's src`() {
        val cleaned = cleanMarkdown("""<img alt="spacer"><img src="https://example.com/a.png" alt="A">""")
        assertFalse(cleaned.contains("<img"))
        assertTrue(cleaned.contains("https://example.com/a.png"))
    }

    @Test
    fun `github blob image url is rewritten to the raw cdn`() {
        assertEquals(
            "https://raw.githubusercontent.com/rukamori/ArchiveTune/main/fastlane/icon.png",
            "https://github.com/rukamori/ArchiveTune/blob/main/fastlane/icon.png".toRawGithubUrl(),
        )
        assertEquals(
            "https://raw.githubusercontent.com/o/r/HEAD/docs/a.png",
            "https://github.com/o/r/blob/HEAD/docs/a.png?raw=true".toRawGithubUrl(),
        )
        assertNull("https://example.com/blob/main/x.png".toRawGithubUrl())
        assertNull("https://github.com/o/r".toRawGithubUrl())
    }

    @Test
    fun `summary with badge image keeps the bold title`() {
        val cleaned = cleanMarkdown(
            """<details>
            <summary><img src="docs/assets/platforms/apple.svg" alt="" width="20" height="20" /> <strong>macOS</strong> · Homebrew</summary>
            Body
            </details>""",
        )
        assertFalse(cleaned.contains("<summary>"))
        assertTrue(cleaned.contains("**"))
        assertTrue(cleaned.contains("macOS"))
        assertTrue(cleaned.contains("docs/assets/platforms/apple.svg"))
    }
}
