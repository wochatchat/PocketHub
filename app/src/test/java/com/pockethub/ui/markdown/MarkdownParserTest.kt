package com.pockethub.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    @Test
    fun `cleaning preserves fenced code while normalizing html outside it`() {
        val source = """
            <p>Intro &amp; <strong>text</strong></p>
            <pre><code class="language-kotlin">val x = &lt;tag&gt;\nprintln(x)</code></pre>
            ```html
            <strong>&amp; should stay raw</strong>
            ```
        """.trimIndent()

        val cleaned = cleanMarkdown(source)
        val blocks = parseMarkdown(cleaned)
        assertTrue(cleaned.contains("Intro &amp; **text**"))
        assertTrue(blocks.any { it is MdBlock.CodeBlock && it.lang == "kotlin" && it.code.contains("<tag>") })
        assertTrue(blocks.any { it is MdBlock.CodeBlock && it.lang == "html" && it.code.contains("<strong>&amp;") })
    }

    @Test
    fun `front matter and html details do not become visible prose`() {
        val source = """
            ---
            title: hidden metadata
            ---
            # README

            <details>
            <summary>Install</summary>

            - Linux
            - Android
            </details>
        """.trimIndent()

        val cleaned = cleanMarkdown(source)
        val blocks = parseMarkdown(cleaned)
        assertFalse(cleaned.contains("title: hidden metadata"))
        assertTrue(blocks.any { it is MdBlock.Heading && it.text == "README" })
        assertTrue(blocks.count { it is MdBlock.ListItem } >= 2)
        assertTrue(blocks.any { it is MdBlock.Paragraph && it.text.contains("Install") })
    }

    @Test
    fun `pipe tables ignore escaped pipes code pipes and link parentheses`() {
        val blocks = parseMarkdown(
            """
            | Name | Example | Link |
            | :--- | :---: | ---: |
            | shell | `a | b` | [x](https://example.com/a_(b)) |
            | escaped | a\|b | value |
            """.trimIndent(),
        )
        val table = blocks.filterIsInstance<MdBlock.Table>().single()
        assertEquals(listOf("Name", "Example", "Link"), table.headers)
        assertEquals(listOf("shell", "`a | b`", "[x](https://example.com/a_(b))"), table.rows[0])
        assertEquals(listOf("escaped", "a|b", "value"), table.rows[1])
        assertEquals(listOf(0, 1, 2), table.alignments)
    }

    @Test
    fun `html tables preserve headerless grids and colspan`() {
        val markdown = cleanMarkdown(
            """
            <table>
              <tr><th>Name</th><th colspan="2" align="center">Platforms</th></tr>
              <tr><td>App</td><td>Android</td><td>Linux</td></tr>
            </table>
            """.trimIndent(),
        )
        val table = parseMarkdown(markdown).filterIsInstance<MdBlock.Table>().single()
        assertEquals(listOf("Name", "Platforms", "Platforms"), table.headers)
        assertEquals(listOf("App", "Android", "Linux"), table.rows.single())
        assertEquals(listOf(0, 1, 1), table.alignments)

        val grid = parseMarkdown(cleanMarkdown("<table><tr><td>A</td><td>B</td></tr></table>"))
            .filterIsInstance<MdBlock.Table>().single()
        assertFalse(grid.hasHeader)
        assertEquals(listOf(listOf("A", "B")), grid.rows)
    }

    @Test
    fun `nested quotes lists and indented code retain block boundaries`() {
        val blocks = parseMarkdown(
            """
            > ## Nested
            >
            > - one
            > - two

                $ echo hello
                output
            """.trimIndent(),
        )
        val quote = blocks.filterIsInstance<MdBlock.QuoteBlocks>().single()
        assertTrue(quote.blocks.any { it is MdBlock.Heading && it.text == "Nested" })
        assertEquals(2, quote.blocks.count { it is MdBlock.ListItem })
        assertTrue(blocks.any { it is MdBlock.CodeBlock && it.code.contains("echo hello") })
    }

    @Test
    fun `truncation closes an open fence before marker`() {
        val source = "```kotlin\n" + "x\n".repeat(120_000)
        val truncated = truncateOversized(source)
        assertTrue(truncated.length > 200_000)
        assertTrue(truncated.contains("\n```\n*[Content too large"))
        val blocks = parseMarkdown(truncated)
        assertTrue(blocks.first() is MdBlock.CodeBlock)
        assertTrue(blocks.last() !is MdBlock.CodeBlock)
    }

    @Test
    fun `reference links support multiline document corpus style definitions`() {
        val source = """
            [Project][repo] supports [docs][].

            [repo]: https://github.com/example/project "Project"
            [docs]: <https://example.com/docs>
        """.trimIndent()
        val resolved = resolveReferenceLinks(source)
        assertTrue(resolved.contains("[Project](https://github.com/example/project)"))
        assertTrue(resolved.contains("[docs](https://example.com/docs)"))
        assertFalse(resolved.contains("[repo]:"))
    }
}
