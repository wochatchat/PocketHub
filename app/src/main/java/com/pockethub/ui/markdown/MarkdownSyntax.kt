package com.pockethub.ui.markdown

/** A matching backtick run, with CommonMark whitespace normalization. */
internal data class CodeSpan(val end: Int, val value: String)

internal fun codeSpanAt(source: String, start: Int): CodeSpan? {
    if (source.getOrNull(start) != '`') return null
    var openEnd = start
    while (source.getOrNull(openEnd) == '`') openEnd++
    val size = openEnd - start
    var cursor = openEnd
    while (cursor < source.length) {
        val next = source.indexOf('`', cursor)
        if (next < 0) return null
        var end = next
        while (source.getOrNull(end) == '`') end++
        if (end - next == size) {
            var value = source.substring(openEnd, next).replace('\n', ' ')
            if (value.startsWith(' ') && value.endsWith(' ') && value.any { it != ' ' }) value = value.drop(1).dropLast(1)
            return CodeSpan(end, value)
        }
        cursor = end
    }
    return null
}

/** Run a text-only transformation without changing code spans, including literal HTML/images. */
internal fun outsideCodeSpans(source: String, transform: (String) -> String): String {
    val result = StringBuilder()
    var start = 0
    var i = 0
    while (i < source.length) {
        if (source[i] == '\\') { i += 2; continue }
        val code = if (source[i] == '`') codeSpanAt(source, i) else null
        if (code != null) {
            result.append(transform(source.substring(start, i)))
            result.append(source, i, code.end)
            i = code.end
            start = i
        } else i++
    }
    return result.append(transform(source.substring(start))).toString()
}

internal data class MarkdownLink(val label: String, val destination: String, val end: Int)

/** Balanced link/image syntax; a title is excluded from the destination. */
internal fun markdownLinkAt(source: String, start: Int): MarkdownLink? {
    if (source.getOrNull(start) != '[') return null
    var brackets = 1
    var i = start + 1
    while (i < source.length && brackets > 0) {
        if (source[i] == '\\') { i += 2; continue }
        val code = if (source[i] == '`') codeSpanAt(source, i) else null
        if (code != null) { i = code.end; continue }
        when (source[i]) { '[' -> brackets++; ']' -> brackets-- }
        if (brackets > 0) i++
    }
    if (brackets != 0 || source.getOrNull(i + 1) != '(') return null
    val label = source.substring(start + 1, i)
    i += 2
    while (source.getOrNull(i)?.isWhitespace() == true) i++
    val destinationStart = i
    var destination: String
    if (source.getOrNull(i) == '<') {
        i++
        val content = i
        while (i < source.length && source[i] != '>') {
            if (source[i] == '\\') i++
            i++
        }
        if (i >= source.length) return null
        destination = source.substring(content, i++)
    } else {
        var parens = 0
        while (i < source.length) {
            if (source[i] == '\\') { i += 2; continue }
            val c = source[i]
            if ((c == ')' && parens == 0) || c.isWhitespace()) break
            if (c == '(') parens++
            if (c == ')') parens--
            if (parens > 32) return null
            i++
        }
        if (i >= source.length) return null
        destination = source.substring(destinationStart, i)
    }
    while (source.getOrNull(i)?.isWhitespace() == true) i++
    val quote = source.getOrNull(i)
    if (quote == '"' || quote == '\'' || quote == '(') {
        val close = if (quote == '(') ')' else quote
        i++
        while (i < source.length && source[i] != close) {
            if (source[i] == '\\') i++
            i++
        }
        if (i >= source.length) return null
        i++
        while (source.getOrNull(i)?.isWhitespace() == true) i++
    }
    if (source.getOrNull(i) != ')') return null
    destination = destination.replace(Regex("\\\\([!\"#$%&'()*+,\\-./:;<=>?@\\[\\]\\\\^_`{|}~])"), "$1")
    return MarkdownLink(label, destination, i + 1)
}

private val HTML_ENTITY = Regex("&(?:#([0-9]+)|#[xX]([0-9A-Fa-f]+)|([A-Za-z][A-Za-z0-9]+));")
private val NAMED_HTML_ENTITIES = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "rarr" to "→", "larr" to "←", "mdash" to "—", "ndash" to "–", "hellip" to "…",
    "times" to "×", "divide" to "÷", "copy" to "©", "reg" to "®", "trade" to "™",
    "bull" to "•", "middot" to "·", "laquo" to "«", "raquo" to "»", "ldquo" to "“",
    "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’",
)

/** Single pass: &amp;lt; is literal &lt;, astral codepoints retain both UTF-16 units. */
internal fun decodeMarkdownEntities(source: String): String =
    HTML_ENTITY.replace(source) { m ->
        val value = if (m.groupValues[3].isNotEmpty()) NAMED_HTML_ENTITIES[m.groupValues[3]] ?: m.value else {
            val code = if (m.groupValues[1].isNotEmpty()) m.groupValues[1].toIntOrNull() else m.groupValues[2].toIntOrNull(16)
            when {
                code == null -> m.value
                code == 0 || code in 0xD800..0xDFFF || code > 0x10FFFF -> "�"
                else -> String(Character.toChars(code))
            }
        }
        value
    }
