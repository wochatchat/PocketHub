package com.pockethub.ui.markdown

import androidx.compose.ui.graphics.Color
import com.pockethub.ui.components.RenderPreparationCache
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Only the structure is theme/context independent. Styled tokens have a separate key and budget. */
internal class MarkdownPreparation {
    private data class RenderKey(
        val source: String,
        val repoContext: String?,
        val defaultBranch: String?,
        val colors: List<Color>,
    )

    private val structures = RenderPreparationCache<String, List<MdBlock>>(
        maxEntries = 24,
        maxWeight = 2_000_000,
        weightOf = { source, blocks -> source.length * 2L + structureWeight(blocks) },
    )
    private val documents = RenderPreparationCache<RenderKey, ParsedDoc>(
        maxEntries = 16,
        maxWeight = 4_000_000,
        weightOf = { key, doc ->
            key.source.length * 2L + structureWeight(doc.blocks.map { it.first }) + doc.inlineParts.entries.sumOf { (text, parts) ->
                text.length * 2L + parts.sumOf {
                    when (it) {
                        is InlineToken.Text -> it.span.length * 2L + it.span.spanStyles.size * 64L +
                            it.span.getStringAnnotations(0, it.span.length).size * 64L
                        is InlineToken.Image -> (it.src.length + it.alt.length + (it.wrapUrl?.length ?: 0)) * 2L + 64L
                    }
                }
            }
        },
    )

    suspend fun prepare(
        markdown: String,
        repoContext: String?,
        defaultBranch: String?,
        ctx: InlineToken.Ctx,
    ): ParsedDoc {
        val context = currentCoroutineContext()
        val checkActive = { context.ensureActive() }
        checkActive()
        // Do not retain the unbounded original input in either cache.
        val source = truncateOversized(markdown)
        val key = RenderKey(source, repoContext, defaultBranch, listOf(
            ctx.codeBackgroundColor, ctx.linkColor, ctx.downloadColor, ctx.imageLinkColor, ctx.externalColor,
        ))
        return documents.getOrPrepare(key) {
            val blocks = structures.getOrPrepare(source) {
                val cleaned = cleanMarkdown(source)
                checkActive()
                parseMarkdown(cleaned, checkActive)
            }
            val inlineParts = LinkedHashMap<String, List<InlineToken>>()
            val gallery = LinkedHashSet<String>()
            fun prepareInline(text: String): List<InlineToken> = inlineParts.getOrPut(text) {
                checkActive()
                renderRichInline(
                    text, ctx.resolver, ctx.imageResolver, ctx.codeBackgroundColor,
                    ctx.linkColor, ctx.downloadColor, ctx.imageLinkColor, ctx.externalColor, checkActive,
                ).also { parts ->
                    parts.filterIsInstance<InlineToken.Image>().forEach { gallery.add(it.src) }
                }
            }
            fun prepareBlock(block: MdBlock): List<InlineToken> {
                checkActive()
                return when (block) {
                    is MdBlock.Heading -> prepareInline(block.text)
                    is MdBlock.Paragraph -> prepareInline(block.text)
                    is MdBlock.Alert -> prepareInline(block.text)
                    is MdBlock.Blockquote -> prepareInline(block.text)
                    is MdBlock.ListItem -> prepareInline(block.text)
                    is MdBlock.QuoteBlocks -> {
                        block.blocks.forEach { prepareBlock(it) }
                        emptyList()
                    }
                    is MdBlock.Table -> {
                        prepareInline("") // Padding cells in ragged rows.
                        block.headers.forEach { prepareInline(it) }
                        block.rows.forEach { row -> row.forEach { prepareInline(it) } }
                        emptyList()
                    }
                    else -> emptyList()
                }
            }
            val prepared = blocks.map { it to prepareBlock(it) }
            ParsedDoc(prepared, null, gallery.toList(), inlineParts)
        }
    }

    private fun structureWeight(blocks: List<MdBlock>): Long = blocks.sumOf { block ->
        128L + when (block) {
            is MdBlock.Heading -> block.text.length * 2L
            is MdBlock.Paragraph -> block.text.length * 2L
            is MdBlock.CodeBlock -> block.code.length * 2L
            is MdBlock.Blockquote -> block.text.length * 2L
            is MdBlock.Alert -> block.text.length * 2L
            is MdBlock.ListItem -> block.text.length * 2L
            is MdBlock.QuoteBlocks -> structureWeight(block.blocks)
            is MdBlock.Table -> (block.headers.sumOf { it.length } + block.rows.sumOf { row -> row.sumOf { it.length } }) * 2L
            MdBlock.HorizontalRule -> 0L
        }
    }
}

internal data class ParsedDoc(
    val blocks: List<Pair<MdBlock, List<InlineToken>>>,
    val error: Throwable?,
    val gallery: List<String> = emptyList(),
    val inlineParts: Map<String, List<InlineToken>> = emptyMap(),
)

internal val sharedMarkdownPreparation = MarkdownPreparation()
