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
    fun `longer closing fences cannot shield later HTML as an inline span`() {
        val source = "````html\n<b>raw</b>\n``````\n\n<p>visible</p>\n\n`` tail ` value ``"
        val blocks = parseMarkdown(cleanMarkdown(source))
        assertEquals("<b>raw</b>", blocks.filterIsInstance<MdBlock.CodeBlock>().single().code)
        assertTrue(blocks.any { it is MdBlock.Paragraph && it.text == "visible" })
        assertTrue(blocks.filterIsInstance<MdBlock.Paragraph>().none { it.text.contains("<p>") })
    }

    @Test
    fun `indented code and shorter inner fences preserve literal HTML and references`() {
        val literal = "<b>raw</b> &amp; ![raw](./raw.png)"
        val indented = "    $literal\n    [ref]: https://example.com/raw\n    tail"
        val indentedBlock = parseMarkdown(cleanMarkdown(indented)).filterIsInstance<MdBlock.CodeBlock>().single()
        assertEquals("$literal\n[ref]: https://example.com/raw\ntail", indentedBlock.code)
        val fenced = "````html\n$literal\n```\nend\n````\n\n<p>after</p>"
        val blocks = parseMarkdown(cleanMarkdown(fenced))
        assertEquals("$literal\n```\nend", blocks.filterIsInstance<MdBlock.CodeBlock>().single().code)
        assertTrue(blocks.any { it is MdBlock.Paragraph && it.text == "after" })
    }

    @Test
    fun `HTML code entities decode once and embedded backticks remain literal`() {
        val paragraph = parseMarkdown(cleanMarkdown("<p>before <code>&lt;b&gt;x&lt;/b&gt; &amp;copy;</code> after</p>"))
            .filterIsInstance<MdBlock.Paragraph>().single()
        assertEquals("before <b>x</b> &copy; after", text(paragraph.text))
        assertEquals("a ` b <tag>", text(cleanMarkdown("<code>a ` b &lt;tag&gt;</code>")))
        assertEquals("literal <code>&amp;</code>", text(cleanMarkdown("`literal <code>&amp;</code>`")))
    }

    @Test
    fun `original librepods supporters retain linked avatars and names without raw syntax`() {
        val source = checkNotNull(javaClass.getResourceAsStream("/readme/reported-followups/librepods/README.md"))
            .use { it.reader().readText() }.substringAfter("# Supporters").substringBefore("# Special Thanks")
        val table = parseMarkdown(cleanMarkdown(source)).filterIsInstance<MdBlock.Table>().single()
        assertFalse(table.hasHeader)
        assertEquals(4, table.rows.size)
        val cells = table.rows.flatten().filter { it.isNotBlank() }
        assertEquals(11, cells.size)
        for (cell in cells) {
            val parts = inline(cell)
            val image = parts.filterIsInstance<InlineToken.Image>().single()
            val name = image.src.substringAfterLast('/').substringBefore(".png")
            val href = "https://github.com/$name"
            assertEquals("$name must retain the avatar target: $cell", href, image.wrapUrl)
            val label = parts.filterIsInstance<InlineToken.Text>().single().span
            assertEquals("\n@$name", label.text.trimEnd())
            assertTrue(label.getStringAnnotations(LINK_TAG, 0, label.length).any { it.item == href })
            assertEquals(48, image.hintW)
            assertEquals(48, image.hintH)
        }
    }

    @Test
    fun `image anchor labels preserve table breaks and balanced image destinations`() {
        for (gap in listOf("<br>", "<br />", "<p></p>", " ", "")) {
            val anchor = "<a href=\"https://example.com/home_(x)\"><img src=\"https://example.com/avatar_(y).png\" alt=\"avatar\" width=\"48\">${gap}<b>Name</b></a>"
            val cell = parseMarkdown(cleanMarkdown("<table><tr><td align=\"center\">$anchor</td></tr></table>"))
                .filterIsInstance<MdBlock.Table>().single().rows.single().single()
            val parts = inline(cell)
            assertEquals("gap=$gap cell=$cell", "https://example.com/home_(x)", parts.filterIsInstance<InlineToken.Image>().single().wrapUrl)
            assertEquals("Name", parts.filterIsInstance<InlineToken.Text>().joinToString("") { it.span.text }.trim())
        }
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
