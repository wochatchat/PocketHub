package com.pockethub.ui.markdown

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class MarkdownSyntaxTest {
    private fun inline(source: String) = renderRichInline(source, LinkResolver { it }, ImageResolver { it },
        Color.Gray, Color.Blue, Color.Magenta, Color.Cyan, Color.Green)
    private fun text(source: String) = inline(source).filterIsInstance<InlineToken.Text>().joinToString("") { it.span.text }

    @Test
    fun `backtick runs and whitespace follow CommonMark code span rules`() {
        assertEquals("a ` b", text("`` a ` b ``"))
        assertEquals(" ", text("` `"))
        assertEquals("  ", text("`  `"))
        assertEquals("a b", text("`a\nb`"))
        assertEquals("**bold**", text("`**bold**`"))
        assertEquals("<b>&amp;</b>", text("`<b>&amp;</b>`"))
    }

    @Test
    fun `entities emit text without opening Markdown syntax or decoding twice`() {
        assertEquals("*literal* &lt; 🚀 😀", text("&#42;literal&#42; &amp;lt; &#x1F680; &#128512;"))
        assertEquals("� � �", text("&#0; &#xD800; &#x110000;"))
        assertEquals("&unknown;", text("&unknown;"))
    }

    @Test
    fun `balanced links preserve parentheses angle destinations and titles`() {
        val linkSource = "[a [b] c](https://example.com/a_(b) \"title\")"
        assertEquals(MarkdownLink("a [b] c", "https://example.com/a_(b)", linkSource.length), markdownLinkAt(linkSource, 0))
        assertEquals("https://example.com/a b", markdownLinkAt("[x](<https://example.com/a b>)", 0)?.destination)
        assertEquals("https://example.com/a(b)", markdownLinkAt("[x](https://example.com/a\\(b\\))", 0)?.destination)
        assertNull(markdownLinkAt("[x](unclosed", 0))
    }

    @Test
    fun `images preserve link targets alt text and escaped code examples`() {
        val images = inline("[![a](https://example.com/a_(b).png)](https://example.com/home_(c))").filterIsInstance<InlineToken.Image>()
        assertEquals(1, images.size)
        assertEquals("https://example.com/a_(b).png", images.single().src)
        assertEquals("https://example.com/home_(c)", images.single().wrapUrl)
        assertTrue(inline("`![a](image.png)`").none { it is InlineToken.Image })
        assertTrue(inline("\\![a](image.png)").none { it is InlineToken.Image })
    }

    @Test
    fun `ragged and headerless tables keep alignment and exact columns`() {
        val source = """
            <table><tr><td align="right">R</td><td align="center">C</td></tr></table>

            L | R
            --- | ---:
            a
            b | c | discarded
        """.trimIndent()
        val tables = parseMarkdown(cleanMarkdown(source)).filterIsInstance<MdBlock.Table>()
        assertEquals(listOf(2, 1), tables[0].alignments)
        assertFalse(tables[0].hasHeader)
        // A body row with no pipe is a valid one-cell GFM row.
        assertEquals(listOf(listOf("a", ""), listOf("b", "c")), tables[1].rows)
    }
}
