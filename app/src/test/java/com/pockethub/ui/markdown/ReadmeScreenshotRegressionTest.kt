package com.pockethub.ui.markdown

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/** Original README sources from the four reported screenshots, pinned with SOURCE.json. */
class ReadmeScreenshotRegressionTest {
    private fun fixture(repo: String): String = checkNotNull(javaClass.getResourceAsStream(
        "/readme/screenshot-regressions/$repo/README.md",
    )).use { it.reader().readText() }

    private suspend fun prepare(source: String): ParsedDoc = MarkdownPreparation().prepare(source, "test/readme", "main",
        InlineToken.Ctx(LinkResolver { it }, ImageResolver { it }, Color.Gray, Color.Blue, Color.Magenta, Color.Cyan, Color.Green))

    @Test
    fun `Orca agent keycaps retain images labels and navigation instead of literal HTML`() = runTest {
        val source = fixture("orca").substringAfter("## Supported Agents").substringBefore("\n## ")
        val doc = prepare(source)
        val tokens = doc.inlineParts.values.flatten()
        val images = tokens.filterIsInstance<InlineToken.Image>()
        assertTrue("Expected agent icons, got $tokens", images.size >= 10)
        val claude = images.single { it.src == "docs/assets/claude-logo.svg" }
        assertEquals(16, claude.hintW)
        assertEquals("https://docs.anthropic.com/claude/docs/claude-code", claude.wrapUrl)
        val visible = tokens.filterIsInstance<InlineToken.Text>().joinToString(" ") { it.span.text }
        assertTrue(visible, visible.contains("Claude Code"))
        assertFalse(visible, visible.contains("<img") || visible.contains("<kbd") || visible.contains("src="))
    }

    @Test
    fun `VoiceStudio HTML hero never turns its indented links and badges into code`() = runTest {
        val source = fixture("voicestudio").substringBefore("## What you can do")
        val doc = prepare(source)
        val code = doc.blocks.map { it.first }.filterIsInstance<MdBlock.CodeBlock>()
        assertTrue("HTML indentation became code: $code", code.isEmpty())
        val tokens = doc.inlineParts.values.flatten()
        assertTrue(tokens.filterIsInstance<InlineToken.Image>().any { it.alt.contains("Trendshift badge") })
        val website = tokens.filterIsInstance<InlineToken.Text>().flatMap { it.span.getStringAnnotations(LINK_TAG, 0, it.span.length) }
        assertTrue(website.toString(), website.any { it.item.startsWith("https://voicestudio.sh/?") })
        assertTrue(tokens.filterIsInstance<InlineToken.Text>().any { it.span.text.contains("简体中文") })
    }

    @Test
    fun `FreeLLMAPI centered provider table remains a four column grid with image hints`() = runTest {
        val source = fixture("freellmapi").substringAfter("## Supported providers").substringBefore("## Compatible CLIs")
        val doc = prepare(source)
        val table = doc.blocks.map { it.first }.filterIsInstance<MdBlock.Table>().single()
        assertFalse(table.hasHeader)
        assertEquals(listOf(1, 1, 1, 1), table.alignments)
        assertEquals(4, table.rows.first().size)
        val first = table.rows.first().map { doc.inlineParts.getValue(it) }
        assertEquals(listOf("Google", "Groq", "Cerebras", "OpenCode Zen"), first.map { parts -> parts.filterIsInstance<InlineToken.Image>().single().alt.substringBefore('\u0003') })
        assertTrue(first.all { parts -> parts.filterIsInstance<InlineToken.Image>().single().hintW == 44 })
        assertTrue(doc.inlineParts.values.flatten().filterIsInstance<InlineToken.Text>().none { it.span.text.contains(HEADERLESS_MARK) || it.span.text.contains(":---:") })
    }

    @Test
    fun `real code outside HTML and encoded keycaps remain literal`() = runTest {
        val source = "<div>\n  <p>\n    <a href=\"https://example.com\">Link</a>\n  </p>\n</div>\n\n" +
            "    <img src=\"literal.svg\">\n\n<kbd>&lt;img src=\"sample.svg\"&gt;</kbd>\n\n" +
            "```html\n<div>\n    <img src=\"fenced.svg\">\n</div>\n```"
        val doc = prepare(source)
        assertEquals(listOf("<img src=\"literal.svg\">", "<div>\n    <img src=\"fenced.svg\">\n</div>"),
            doc.blocks.map { it.first }.filterIsInstance<MdBlock.CodeBlock>().map { it.code })
        assertTrue(doc.inlineParts.values.flatten().filterIsInstance<InlineToken.Text>().any { it.span.text == "<img src=\"sample.svg\">" })
        assertTrue(doc.inlineParts.values.flatten().none { it is InlineToken.Image })
    }
}
