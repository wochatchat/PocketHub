package com.pockethub.ui.markdown

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class NestedTableRegressionTest {
    private fun source(repo: String): String = checkNotNull(javaClass.getResourceAsStream(
        "/readme/screenshot-regressions/$repo/README.md",
    )).use { it.reader().readText() }.substringAfter("## 截图").substringBefore("\n## ")

    private suspend fun prepare(source: String): ParsedDoc = MarkdownPreparation().prepare(source, "test/readme", "main",
        InlineToken.Ctx(LinkResolver { it }, ImageResolver { it }, Color.Gray, Color.Blue, Color.Magenta, Color.Cyan, Color.Green))

    @Test
    fun `original YunX br headers keep all six pictures and their captions inside one table`() = runTest {
        val doc = prepare(source("yunx"))
        val table = doc.blocks.map { it.first }.filterIsInstance<MdBlock.Table>().single()
        assertEquals(3, table.headers.size)
        assertEquals(4, table.rows.size)
        assertEquals(listOf(1, 1, 1), table.alignments)
        assertEquals(listOf("images/Link.jpg", "images/Parsing.jpg", "images/Download.jpg", "images/Login.jpg", "images/Setting.jpg", "images/about.jpg"),
            table.rows.flatten().flatMap { doc.inlineParts.getValue(it) }.filterIsInstance<InlineToken.Image>().map { it.src })
        assertTrue("Table delimiters leaked into paragraphs: ${doc.blocks}", doc.blocks.none { it.first is MdBlock.Paragraph })
        assertTrue(doc.inlineParts.values.flatten().filterIsInstance<InlineToken.Text>().any { it.span.text == "分享解析" })
    }

    @Test
    fun `pipe cells retain image links emphasis code and separate lines`() = runTest {
        val doc = prepare("| Picture | Notes |\n| --- | --- |\n" +
            "| [![screen](./screen.png)](https://example.com/full)<br>**Caption**<br>[Details](./guide) | top<br>bottom `a\\|b` |")
        val table = doc.blocks.map { it.first }.filterIsInstance<MdBlock.Table>().single()
        assertEquals(2, table.rows.single().size)
        val left = doc.inlineParts.getValue(table.rows.single().first())
        assertEquals("https://example.com/full", left.filterIsInstance<InlineToken.Image>().single().wrapUrl)
        val span = left.filterIsInstance<InlineToken.Text>().single().span
        assertEquals("\nCaption\nDetails", span.text)
        assertEquals("./guide", span.getStringAnnotations(LINK_TAG, 0, span.length).single().item)
        val right = doc.inlineParts.getValue(table.rows.single()[1]).filterIsInstance<InlineToken.Text>().single().span.text
        assertEquals("top\nbottom a|b", right)
    }

    @Test
    fun `HTML table nested image paragraphs and links retain cell boundaries and line breaks`() = runTest {
        val doc = prepare("<table><tr><td align=\"center\"><p><a href=\"https://example.com/full\"><img src=\"screen.png\" width=\"80\"></a></p>" +
            "<p><strong>Caption</strong><br><a href=\"guide.html\">Details</a></p></td><td>top<br>bottom</td></tr></table>")
        val table = doc.blocks.map { it.first }.filterIsInstance<MdBlock.Table>().single()
        assertFalse(table.hasHeader)
        assertEquals(2, table.rows.single().size)
        val left = doc.inlineParts.getValue(table.rows.single().first())
        val image = left.filterIsInstance<InlineToken.Image>().single()
        assertEquals("https://example.com/full", image.wrapUrl)
        assertEquals(80, image.hintW)
        val text = left.filterIsInstance<InlineToken.Text>().joinToString("") { it.span.text }.trim()
        assertEquals("Caption\nDetails", text)
        assertEquals("top\nbottom", doc.inlineParts.getValue(table.rows.single()[1]).filterIsInstance<InlineToken.Text>().single().span.text)
    }

    @Test
    fun `table break handling does not change prose or literal code`() = runTest {
        val doc = prepare("before | middle<br>after\n\n`x<br>y`\n\n```html\n| <br> |\n| --- |\n```\n\n" +
            "| A | B |\n| --- | --- |\n| `<br>` | ![x](x.png)<br>label |")
        val table = doc.blocks.map { it.first }.filterIsInstance<MdBlock.Table>().single()
        assertEquals("<br>", doc.inlineParts.getValue(table.rows.single().first()).filterIsInstance<InlineToken.Text>().single().span.text)
        assertTrue(doc.inlineParts.values.flatten().filterIsInstance<InlineToken.Text>().any { it.span.text == "before | middle\nafter" })
        assertEquals("| <br> |\n| --- |", doc.blocks.map { it.first }.filterIsInstance<MdBlock.CodeBlock>().single().code)
    }

    @Test
    fun `quoted nested screenshot table keeps cell breaks within its quote`() = runTest {
        val doc = prepare("> > | <br> | Notes |\n> > | --- | --- |\n> > | ![screen](screen.png)<br>Caption | first<br>second |\n\nAfter<br>table")
        fun flatten(blocks: List<MdBlock>): List<MdBlock> = blocks.flatMap { if (it is MdBlock.QuoteBlocks) flatten(it.blocks) else listOf(it) }
        val table = flatten(doc.blocks.map { it.first }).filterIsInstance<MdBlock.Table>().single()
        assertEquals(2, table.headers.size)
        assertEquals("\nCaption", doc.inlineParts.getValue(table.rows.single().first()).filterIsInstance<InlineToken.Text>().single().span.text)
        assertEquals("first\nsecond", doc.inlineParts.getValue(table.rows.single()[1]).filterIsInstance<InlineToken.Text>().single().span.text)
        assertTrue(doc.inlineParts.values.flatten().filterIsInstance<InlineToken.Text>().any { it.span.text == "After\ntable" })
    }

    @Test
    fun `original GKD keeps an eight image four column table`() = runTest {
        val doc = prepare(source("gkd"))
        val table = doc.blocks.map { it.first }.filterIsInstance<MdBlock.Table>().single()
        assertEquals(4, table.headers.size)
        assertEquals(listOf(4, 4), table.rows.map { it.size })
        assertEquals(8, table.rows.flatten().flatMap { doc.inlineParts.getValue(it) }.filterIsInstance<InlineToken.Image>().size)
    }
}
