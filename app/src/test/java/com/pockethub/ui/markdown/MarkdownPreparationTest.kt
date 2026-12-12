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
        val paragraph = parseMarkdown(source).single() as MdBlock.Paragraph
        val parts = inline(paragraph.text)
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
    fun `ReVanced README retains one sided picture hints theme variants and wrapped links`() = runTest {
        val source = checkNotNull(javaClass.getResourceAsStream("/readme/revanced-manager/README.md")).use { it.reader().readText() }
        val doc = MarkdownPreparation().prepare(source, "ReVanced/revanced-manager", "main", ctx("ReVanced/revanced-manager"))
        assertNull(doc.error)
        val images = doc.inlineParts.values.flatten().filterIsInstance<InlineToken.Image>()
        assertEquals(10, images.size)
        val headline = images.first()
        assertEquals(256, headline.hintW)
        assertEquals(0, headline.hintH)
        assertTrue(headline.src.endsWith("revanced-headline-vertical-light.svg"))
        assertTrue(headline.alt.contains("revanced-headline-vertical-dark.svg"))
        val icons = images.filter { it.wrapUrl != null }
        assertEquals(7, icons.size)
        assertTrue(icons.all { it.hintH == 24 && it.hintW == 0 })
        assertTrue(icons.any { it.wrapUrl == "https://github.com/ReVanced" })
        assertTrue(icons.any { it.src.contains("270108715") && it.alt.contains("270180600") })
    }

    @Test
    fun `entity spacing keeps icon runs together and explicit breaks separate rows`() {
        val first = "![a](https://example.com/a.svg)"
        val second = "![b](https://example.com/b.svg)"
        for (space in listOf("&nbsp;&nbsp;", "&#160;", "&#xA0;", "\u00A0", " ")) {
            val parts = inline("$first$space$second")
            assertEquals(space, 2, parts.size)
            assertTrue(parts.all { it is InlineToken.Image })
        }
        val parts = inline("$first\n$second")
        assertEquals(3, parts.size)
        assertEquals("\n", (parts[1] as InlineToken.Text).span.text)
    }

    @Test
    fun `prepared image rows merge soft wraps and preserve Markdown and HTML hard breaks`() = runTest {
        val first = "![a](https://example.com/a.svg)"
        val second = "![b](https://example.com/b.svg)"
        val preparation = MarkdownPreparation()
        for (gap in listOf("\n", " \n ", "&nbsp;\n&nbsp;")) {
            val doc = preparation.prepare("$first$gap$second", "owner/repo", "main", ctx())
            val parts = doc.blocks.single().second
            assertEquals(gap, 2, parts.size)
            assertTrue(parts.all { it is InlineToken.Image })
        }
        for (gap in listOf("  \n", "\\\n", "<br>", "<br/>")) {
            val doc = preparation.prepare("$first$gap$second", "owner/repo", "main", ctx())
            val parts = doc.blocks.single().second
            assertEquals(gap, 3, parts.size)
            assertTrue(parts.first() is InlineToken.Image && parts.last() is InlineToken.Image)
            assertEquals(gap, "\n", (parts[1] as InlineToken.Text).span.text)
        }
    }

    @Test
    fun `ReVanced centered HTML keeps a single social row after explicit breaks`() = runTest {
        val source = checkNotNull(javaClass.getResourceAsStream("/readme/revanced-manager/README.md")).use { it.reader().readText() }
        val doc = MarkdownPreparation().prepare(source, "ReVanced/revanced-manager", "main", ctx("ReVanced/revanced-manager"))
        val (block, parts) = doc.blocks.single { (_, parts) -> parts.filterIsInstance<InlineToken.Image>().count { it.wrapUrl != null } == 7 }
        assertTrue(block is MdBlock.Paragraph && block.centered)
        val firstIcon = parts.indexOfFirst { it is InlineToken.Image && it.wrapUrl != null }
        assertTrue(parts.subList(firstIcon, firstIcon + 7).all { it is InlineToken.Image && it.wrapUrl != null })
    }

    @Test
    fun `picture dimensions and both theme URLs survive inline extraction together`() {
        val source = "<picture><source media=\"(prefers-color-scheme: dark)\" srcset=\"./dark.svg\">" +
            "<source srcset=\"./light.svg\" media=\"(prefers-color-scheme: light)\">" +
            "<img alt=\"logo\" width=\"120\" src=\"./fallback.svg\"></picture>"
        val image = inline(cleanMarkdown(source)).filterIsInstance<InlineToken.Image>().single()
        assertEquals(120, image.hintW)
        assertEquals(0, image.hintH)
        assertTrue(image.src.endsWith("fallback.svg"))
        assertEquals("logo\u0003https://raw.githubusercontent.com/owner/repo/main/dark.svg\u0002https://raw.githubusercontent.com/owner/repo/main/light.svg", image.alt)
    }

    @Test
    fun `invalid numeric HTML dimensions cannot crash cleaning or match unrelated attributes`() {
        for (dimension in listOf("NaN", "Infinity", "-Infinity", "0", "-20", "100%")) {
            val image = inline(cleanMarkdown("<img src=\"x.svg\" width=\"$dimension\" height=\"24px\">"))
                .filterIsInstance<InlineToken.Image>().single()
            assertEquals(0, image.hintW)
            assertEquals(24, image.hintH)
        }
        val image = inline(cleanMarkdown("<img src=\"x.svg\" data-width=\"300\" height=\"24px\">"))
            .filterIsInstance<InlineToken.Image>().single()
        assertEquals(0, image.hintW)
        assertEquals(24, image.hintH)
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
