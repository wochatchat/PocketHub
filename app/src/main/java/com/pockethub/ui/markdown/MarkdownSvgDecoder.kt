package com.pockethub.ui.markdown

import coil.ImageLoader
import coil.decode.Decoder
import coil.decode.ImageSource
import coil.decode.SvgDecoder
import coil.fetch.SourceResult
import coil.request.Options
import kotlinx.coroutines.runInterruptible
import okio.Buffer

private val SVG_STYLE = Regex("<style\\b[^>]*>([\\s\\S]*?)</style\\s*>", RegexOption.IGNORE_CASE)
private val CSS_MEDIA = Regex("@media\\s*([^{}]+)\\{", RegexOption.IGNORE_CASE)
private val CSS_ROOT = Regex(":root\\s*\\{([^{}]*)}")
private val CSS_VARIABLE = Regex("(--[a-zA-Z0-9_-]+)\\s*:\\s*([^;{}]+)(?:;|$)")

/** Match CSS braces/parentheses without treating quoted data URLs as CSS syntax. */
private fun closingCssDelimiter(source: String, start: Int, open: Char, close: Char): Int? {
    var depth = 1
    var quote: Char? = null
    var i = start
    while (i < source.length) {
        val c = source[i]
        if (c == '\\') { i += 2; continue }
        if (quote != null) {
            if (c == quote) quote = null
        } else when (c) {
            '\'', '"' -> quote = c
            open -> depth++
            close -> if (--depth == 0) return i
        }
        i++
    }
    return null
}

private fun selectSvgThemeCss(css: String, dark: Boolean): String = buildString {
    var cursor = 0
    while (cursor < css.length) {
        val media = CSS_MEDIA.find(css, cursor) ?: break
        val end = closingCssDelimiter(css, media.range.last + 1, '{', '}') ?: break
        append(css, cursor, media.range.first)
        val query = media.groupValues[1].lowercase()
        val body = css.substring(media.range.last + 1, end)
        if (query.contains("prefers-color-scheme")) {
            val selected = if (dark) query.contains("dark") else query.contains("light")
            if (selected) append(body)
        } else append(css, media.range.first, end + 1)
        cursor = end + 1
    }
    append(css, cursor, css.length)
}

private fun resolveSvgVariables(source: String, variables: Map<String, String>, resolving: Set<String> = emptySet()): String = buildString {
    var cursor = 0
    while (cursor < source.length) {
        val start = source.indexOf("var(", cursor)
        if (start < 0) break
        val end = closingCssDelimiter(source, start + 4, '(', ')') ?: break
        append(source, cursor, start)
        val expression = source.substring(start + 4, end)
        val key = expression.substringBefore(',').trim()
        val fallback = expression.substringAfter(',', "").trim().takeIf { it.isNotEmpty() }
        val value = variables[key]?.takeIf { key !in resolving && resolving.size < 16 }
        val replacement = when {
            value != null -> resolveSvgVariables(value, variables, resolving + key)
            fallback != null && resolving.size < 16 -> resolveSvgVariables(fallback, variables, resolving + key)
            else -> source.substring(start, end + 1)
        }
        append(replacement)
        cursor = end + 1
    }
    append(source, cursor, source.length)
}

/** Materialize root palette variables that AndroidSVG 1.4 cannot evaluate itself. */
internal fun resolveMarkdownSvgCss(svg: String, dark: Boolean): String {
    if (!svg.contains("var(")) return svg
    val variables = LinkedHashMap<String, String>()
    val selected = SVG_STYLE.replace(svg) { style ->
        val css = selectSvgThemeCss(style.groupValues[1], dark)
        val withoutDefinitions = CSS_ROOT.replace(css) { root ->
            CSS_VARIABLE.findAll(root.groupValues[1]).forEach { variable ->
                variables[variable.groupValues[1]] = variable.groupValues[2].trim()
            }
            val remaining = CSS_VARIABLE.replace(root.groupValues[1], "").trim()
            if (remaining.isEmpty()) "" else ":root{$remaining}"
        }
        "<style>$withoutDefinitions</style>"
    }
    return resolveSvgVariables(selected, variables)
}

/** Request-local adapter: raster/GIF decoders and metadata probing keep their existing paths. */
internal class MarkdownSvgDecoderFactory(private val dark: Boolean) : Decoder.Factory {
    override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder? {
        val original = SvgDecoder.Factory().create(result, options, imageLoader) ?: return null
        return Decoder {
            // Bound the extra text copy; original decoding is already bounded by request size.
            val svg = runInterruptible {
                result.source.source().peek().use { peek ->
                    if (peek.request(4_000_001)) null else peek.readUtf8()
                }
            }
            if (svg == null || !svg.contains("var(")) original.decode() else {
                val resolved = runInterruptible { resolveMarkdownSvgCss(svg, dark) }
                ImageSource(Buffer().writeUtf8(resolved), options.context).use { source ->
                    SvgDecoder(source, options).decode()
                }
            }
        }
    }
}
