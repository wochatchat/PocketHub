package com.pockethub.ui.markdown

private val HTML_LAYOUT_TAG = Regex(
    "<!--|</?([a-zA-Z][a-zA-Z0-9]*)\\b[^>]*>",
)
private val HTML_LAYOUT_CONTAINERS = setOf("div", "p", "table", "thead", "tbody", "tfoot", "tr", "td", "th", "section", "article", "figure", "figcaption", "center", "details", "summary", "ul", "ol", "li", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6")
private val HTML_LAYOUT_FENCE = Regex("^((?: {0,3}> ?)*) {0,3}(`{3,}|~{3,})(.*)$")

/** HTML wrapper indentation is layout whitespace, not an indented Markdown code block. */
internal fun normalizeHtmlLayoutIndentation(source: String): String {
    val containers = mutableListOf<String>()
    val lines = source.lines()
    val result = ArrayList<String>(lines.size)
    var fence: String? = null
    var fenceQuotes = 0
    var inComment = false
    var index = 0
    while (index < lines.size) {
        val line = lines[index]
        val marker = HTML_LAYOUT_FENCE.matchEntire(line)
        val activeFence = fence
        if (activeFence != null) {
            result += line
            if (marker != null && marker.groupValues[1].count { it == '>' } == fenceQuotes &&
                marker.groupValues[2][0] == activeFence[0] && marker.groupValues[2].length >= activeFence.length &&
                marker.groupValues[3].isBlank()
            ) fence = null
            index++
            continue
        }
        if (marker != null && (marker.groupValues[2][0] != '`' || '`' !in marker.groupValues[3])) {
            fence = marker.groupValues[2]
            fenceQuotes = marker.groupValues[1].count { it == '>' }
            result += line
            index++
            continue
        }
        // Genuine indented examples cannot open an HTML container for later prose.
        if (containers.isEmpty() && !inComment && line.startsWith("    ") &&
            (index == 0 || lines[index - 1].isBlank())
        ) {
            do {
                result += lines[index++]
            } while (index < lines.size && (lines[index].startsWith("    ") ||
                    lines[index].isBlank() && lines.getOrNull(index + 1)?.startsWith("    ") == true))
            continue
        }
        result += if (containers.isNotEmpty()) line.trimStart(' ', '\t') else line
        outsideCodeSpans(line) { plain ->
            var cursor = 0
            while (cursor < plain.length) {
                if (inComment) {
                    val end = plain.indexOf("-->", cursor)
                    if (end < 0) break
                    inComment = false
                    cursor = end + 3
                } else {
                    val tag = HTML_LAYOUT_TAG.find(plain, cursor) ?: break
                    cursor = tag.range.last + 1
                    if (tag.value == "<!--") {
                        inComment = true
                        continue
                    }
                    val name = tag.groupValues[1].lowercase()
                    if (name !in HTML_LAYOUT_CONTAINERS) continue
                    if (tag.value.startsWith("</")) {
                        val open = containers.indexOfLast { it == name }
                        if (open >= 0) containers.subList(open, containers.size).clear()
                    } else if (!tag.value.endsWith("/>") && containers.size < 64) {
                        containers += name
                    }
                }
            }
            plain
        }
        index++
    }
    return result.joinToString("\n")
}
