package com.pockethub.ui.repo

import androidx.compose.ui.text.AnnotatedString
import com.pockethub.ui.components.RenderPreparationCache
import com.pockethub.ui.markdown.CodeHighlighter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class PreparedCode(
    val lineCount: Int,
    val gutterText: String,
    val highlighted: AnnotatedString,
)

/** Retains only the preview prefix, never the original (potentially much larger) source file. */
internal class CodePreparation {
    private data class Key(val source: String, val language: String, val palette: CodeHighlighter.Palette)

    private val cache = RenderPreparationCache<Key, PreparedCode>(
        maxEntries = 8,
        maxWeight = 3_000_000,
        weightOf = { key, value ->
            key.source.length * 4L + value.gutterText.length * 2L + value.highlighted.spanStyles.size * 64L
        },
    )

    suspend fun prepare(code: String, fileName: String, palette: CodeHighlighter.Palette): PreparedCode {
        val context = currentCoroutineContext()
        context.ensureActive()
        var end = code.length.coerceAtMost(200_000)
        if (end < code.length && end > 0 && code[end - 1].isHighSurrogate() && code[end].isLowSurrogate()) end--
        val source = code.substring(0, end)
        val key = Key(source, CodeHighlighter.languageFor(fileName), palette)
        return cache.getOrPrepare(key) {
            var lineCount = 1
            source.forEachIndexed { index, char ->
                if (index % 1024 == 0) context.ensureActive()
                if (char == '\n') lineCount++
            }
            val gutterText = buildString {
                for (line in 1..lineCount) {
                    if (line % 256 == 0) context.ensureActive()
                    if (line > 1) append('\n')
                    append(line)
                }
            }
            PreparedCode(lineCount, gutterText, CodeHighlighter.highlight(source, fileName, palette) { context.ensureActive() })
        }
    }
}

internal val sharedCodePreparation = CodePreparation()
