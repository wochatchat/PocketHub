package com.pockethub.ui.markdown

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class MarkdownPreparationTest {
    private fun ctx(repo: String = "owner/repo", branch: String = "main", color: Color = Color.Blue) = InlineToken.Ctx(
        resolver = LinkResolver { ref -> when {
            ref.startsWith("https://") -> ref
            ref.startsWith('#') -> "https://github.com/$repo/issues/${ref.drop(1)}"
            ref.startsWith('@') -> "https://github.com/${ref.drop(1)}"
            else -> "https://github.com/$repo/$ref"
        } },
        imageResolver = ImageResolver { src -> if (src.startsWith("https://")) src else "https://raw.githubusercontent.com/$repo/$branch/${src.removePrefix("./")}" },
        codeBackgroundColor = Color.Gray,
        linkColor = color,
        downloadColor = Color.Magenta,
        imageLinkColor = Color.Cyan,
        externalColor = Color.Green,
    )

    private fun inline(source: String, checkActive: () -> Unit = {}): List<InlineToken> {
        val c = ctx()
        return renderRichInline(source, c.resolver, c.imageResolver, c.codeBackgroundColor,
            c.linkColor, c.downloadColor, c.imageLinkColor, c.externalColor, checkActive)
    }

    private fun text(parts: List<InlineToken>): String = parts.filterIsInstance<InlineToken.Text>().joinToString("") { it.span.text }

    @Test
    fun `revisit reuses prepared document with fresh resolver objects`() = runTest {
        val preparation = MarkdownPreparation()
        val source = "# README\n\nHello **world** #123 and ![shot](./shot.png)"
        val first = preparation.prepare(source, "owner/repo", "main", ctx())
        val second = preparation.prepare(source, "owner/repo", "main", ctx())
        assertSame(first, second)
        assertEquals(listOf("https://raw.githubusercontent.com/owner/repo/main/shot.png"), second.gallery)
    }

    @Test
    fun `theme change reuses structure and rebuilds colored tokens`() = runTest {
        val preparation = MarkdownPreparation()
        val source = "See #123"
        val blue = preparation.prepare(source, "owner/repo", "main", ctx(color = Color.Blue))
        val red = preparation.prepare(source, "owner/repo", "main", ctx(color = Color.Red))
        assertSame(blue.blocks.single().first, red.blocks.single().first)
        val blueText = blue.blocks.single().second.filterIsInstance<InlineToken.Text>().single().span
        val redText = red.blocks.single().second.filterIsInstance<InlineToken.Text>().single().span
        assertTrue(blueText.spanStyles.any { it.item.color == Color.Blue })
        assertTrue(redText.spanStyles.any { it.item.color == Color.Red })
        assertNotSame(blue, red)
    }

    @Test
    fun `repository and branch changes resolve their own links and images`() = runTest {
        val preparation = MarkdownPreparation()
        val source = "See #123 ![shot](./shot.png)"
        for ((repo, branch) in listOf("owner/repo" to "main", "other/repo" to "main", "owner/repo" to "dev")) {
            val doc = preparation.prepare(source, repo, branch, ctx(repo, branch))
            assertEquals(listOf("https://raw.githubusercontent.com/$repo/$branch/shot.png"), doc.gallery)
            val span = doc.blocks.single().second.filterIsInstance<InlineToken.Text>().single().span
            assertEquals("https://github.com/$repo/issues/123", span.getStringAnnotations(LINK_TAG, 0, span.length).single().item)
        }
    }

    @Test
    fun `table cells and quoted blocks are prepared with gallery in document order`() = runTest {
        val preparation = MarkdownPreparation()
        val source = """
            ![intro](intro.png)

            > ## Quote
            > - ![quote](quote.png)

            | Name | Shot |
            | --- | --- |
            | **entry** | ![table](table.png) |
            | short |
        """.trimIndent()
        val doc = preparation.prepare(source, "owner/repo", "main", ctx())
        assertEquals(listOf("intro.png", "quote.png", "table.png").map {
            "https://raw.githubusercontent.com/owner/repo/main/$it"
        }, doc.gallery)
        assertEquals("entry", text(doc.inlineParts.getValue("**entry**")))
        assertTrue(doc.inlineParts.containsKey("Quote"))
        assertTrue(doc.inlineParts.containsKey(""))
        assertEquals("short", text(doc.inlineParts.getValue("short")))
    }

    @Test
    fun `only capped preview is retained when oversized document tail changes`() = runTest {
        val preparation = MarkdownPreparation()
        val prefix = "line\n".repeat(40_001)
        val first = preparation.prepare(prefix + "tail one", "owner/repo", "main", ctx())
        val second = preparation.prepare(prefix + "tail two", "owner/repo", "main", ctx())
        assertSame(first, second)
        assertTrue(first.blocks.any { (block, _) -> block is MdBlock.Paragraph && block.text.contains("Content too large") })
    }

    @Test
    fun `empty documents are cached and failures allow retry`() = runTest {
        val preparation = MarkdownPreparation()
        val empty = preparation.prepare("", null, null, ctx())
        assertSame(empty, preparation.prepare("", null, null, ctx()))
        val broken = ctx().copy(imageResolver = ImageResolver { throw IllegalArgumentException("resolver failed") })
        try {
            preparation.prepare("![a](a.png)", "owner/repo", "main", broken)
            fail("expected resolver failure")
        } catch (expected: IllegalArgumentException) {
            assertEquals("resolver failed", expected.message)
        }
        assertEquals(1, preparation.prepare("![a](a.png)", "owner/repo", "main", ctx()).gallery.size)
    }

    @Test
    fun `long plain paragraph preserves unicode and images after nonzero offsets`() {
        val prefix = "普通文字 😀 alpha ".repeat(8_000)
        val parts = inline(prefix + "![shot](./shot.png) trailing [![badge](badge.svg)](https://example.com)")
        assertEquals(prefix + " trailing ", text(parts))
        val images = parts.filterIsInstance<InlineToken.Image>()
        assertEquals(2, images.size)
        assertEquals("https://raw.githubusercontent.com/owner/repo/main/shot.png", images[0].src)
        assertEquals("https://example.com", images[1].wrapUrl)
    }

    @Test
    fun `issue and mention shortcuts retain every character after their spans`() {
        val parts = inline("Before #123 middle @someone trailing #456 end")
        assertEquals("Before #123 middle @someone trailing #456 end", text(parts))
        val span = parts.filterIsInstance<InlineToken.Text>().single().span
        assertEquals(3, span.getStringAnnotations(LINK_TAG, 0, span.length).size)
    }

    @Test
    fun `offset matching keeps rich links email escapes and adjacent badges`() {
        val source = "Prefix [**bold**](https://example.com) user@example.com \\*literal\\* " +
            "[![a](a.svg)](https://example.com) \n [ \n ![b](b.svg) \n ](https://example.com)"
        val parts = inline(source)
        assertEquals("Prefix bold user@example.com *literal* ", text(parts))
        assertEquals(2, parts.filterIsInstance<InlineToken.Image>().size)
        val span = parts.filterIsInstance<InlineToken.Text>().single().span
        assertEquals(2, span.getStringAnnotations(LINK_TAG, 0, span.length).size)
        assertTrue(span.spanStyles.any { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold })
    }

    @Test
    fun `block-looking lines without valid block syntax always advance`() {
        val source = "#no-space\n```bad`syntax\nbody\n```\n#\n######\nend"
        var checks = 0
        val blocks = parseMarkdown(source) {
            check(++checks < 100) { "parser made no progress" }
        }
        assertTrue(blocks.any { it is MdBlock.Paragraph && it.text == "#no-space" })
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 1 && it.text.isEmpty() })
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 6 && it.text.isEmpty() })
        assertTrue(blocks.last() is MdBlock.Paragraph)
    }

    @Test
    fun `centered paragraph keeps cached block key without leaking layout markers`() = runTest {
        val preparation = MarkdownPreparation()
        val source = "<div align=\"center\">\n\ncenter **bold** [link](https://example.com)\n\n</div>"
        val doc = preparation.prepare(source, "owner/repo", "main", ctx())
        val block = doc.blocks.single().first as MdBlock.Paragraph
        assertTrue(block.centered)
        val parts = doc.inlineParts.getValue(block.text)
        assertEquals("center bold link", text(parts))
        assertFalse(text(parts).contains(CENTER_MARK))
        val span = parts.filterIsInstance<InlineToken.Text>().single().span
        assertEquals("https://example.com", span.getStringAnnotations(LINK_TAG, 0, span.length).single().item)
        assertSame(doc, preparation.prepare(source, "owner/repo", "main", ctx()))
    }

    @Test
    fun `inline and block scans propagate cancellation`() {
        var checks = 0
        try {
            inline("alpha beta ".repeat(1_000)) {
                if (++checks == 20) throw CancellationException("inline cancelled")
            }
            fail("inline did not cancel")
        } catch (expected: CancellationException) {
            assertEquals("inline cancelled", expected.message)
        }
        try {
            parseMarkdown("# title\n\ntext\n") { throw CancellationException("blocks cancelled") }
            fail("blocks did not cancel")
        } catch (expected: CancellationException) {
            assertEquals("blocks cancelled", expected.message)
        }
    }
}
