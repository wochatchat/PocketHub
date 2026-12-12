package com.pockethub.ui.repo

import androidx.compose.ui.graphics.Color
import com.pockethub.ui.markdown.CodeHighlighter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class CodePreparationTest {
    private val palette = CodeHighlighter.Palette(Color.Blue, Color.Green, Color.Gray, Color.Red, Color.Magenta)

    @Test
    fun `same preview and language reuse highlighted result across file viewers`() = runTest {
        val preparation = CodePreparation()
        val first = preparation.prepare("val value = 123\n", "a.kt", palette)
        assertSame(first, preparation.prepare("val value = 123\n", "path/b.kts", palette))
        assertEquals(2, first.lineCount)
        assertEquals("1\n2", first.gutterText)
        assertEquals("val value = 123\n", first.highlighted.text)
        assertTrue(first.highlighted.spanStyles.isNotEmpty())
    }

    @Test
    fun `theme and language changes have independent entries`() = runTest {
        val preparation = CodePreparation()
        val kotlin = preparation.prepare("val value = 123", "a.kt", palette)
        val plain = preparation.prepare("val value = 123", "a.txt", palette)
        val recolored = preparation.prepare("val value = 123", "a.kt", palette.copy(keyword = Color.Cyan))
        assertTrue(plain.highlighted.spanStyles.isEmpty())
        assertTrue(recolored.highlighted.spanStyles.any { it.item.color == Color.Cyan })
        assertNotSame(kotlin, plain)
        assertNotSame(kotlin, recolored)
    }

    @Test
    fun `empty trailing blank crlf and unicode source retain line counts and bytes`() = runTest {
        val preparation = CodePreparation()
        for (source in listOf("", "\n", "a\n\n", "name=你好😀\r\n#comment\r\n")) {
            val prepared = preparation.prepare(source, "file.properties", palette)
            assertEquals(source.count { it == '\n' } + 1, prepared.lineCount)
            assertEquals(source, prepared.highlighted.text)
            assertEquals((1..prepared.lineCount).joinToString("\n"), prepared.gutterText)
        }
    }

    @Test
    fun `large source caches only capped prefix and never splits surrogate pair`() = runTest {
        val preparation = CodePreparation()
        val prefix = "a".repeat(199_999)
        val first = preparation.prepare(prefix + "😀tail", "a.txt", palette)
        assertEquals(prefix, first.highlighted.text)
        assertFalse(first.highlighted.text.last().isHighSurrogate())
        assertSame(first, preparation.prepare(prefix + "😀other tail", "b.txt", palette))
    }

    @Test
    fun `all tokenizer families propagate cancellation inside their scan`() {
        for (fileName in listOf("a.kt", "a.json", "a.xml", "a.yml", "a.sh", "a.md", "a.properties")) {
            var checks = 0
            try {
                CodeHighlighter.highlight("alpha: 123\n".repeat(100), fileName, palette) {
                    if (++checks == 3) throw CancellationException(fileName)
                }
                fail("$fileName did not cancel")
            } catch (expected: CancellationException) {
                assertEquals(fileName, expected.message)
            }
        }
    }
}
