package com.pockethub.ui.markdown

import androidx.compose.ui.graphics.Color
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Authored semantic expectations; every generated document uses the production preparation chain. */
class ReadmeCorpusTest {
    private data class Probe(
        val name: String,
        val source: String,
        val visible: List<String> = emptyList(),
        val code: List<String> = emptyList(),
        val links: List<String> = emptyList(),
        val images: List<String> = emptyList(),
        val shape: ((List<MdBlock>) -> Boolean)? = null,
    )

    private val ctx = InlineToken.Ctx(
        LinkResolver { ref -> when {
            ref.startsWith("http") || ref.startsWith("mailto:") -> ref
            ref.startsWith('#') -> "https://github.com/test/readme/issues/${ref.drop(1)}"
            else -> "https://github.com/test/readme/${ref.removePrefix("./")}"
        } },
        ImageResolver { src -> if (src.startsWith("http")) src else "https://raw.githubusercontent.com/test/readme/main/${src.removePrefix("./")}" },
        Color.Gray, Color.Blue, Color.Magenta, Color.Cyan, Color.Green,
    )

    private fun probes(r: Random, id: String): List<Probe> {
        val n = r.nextInt(100, 9999)
        val word = listOf("安装", "繁體", "café", "Δοκιμή", "مرحبا", "emoji😀")[r.nextInt(6)] + id
        val fence = "`".repeat(r.nextInt(3, 7))
        val code = "<b>$word</b> &amp; ![literal](./raw_$n.png)"
        val url = "https://example.com/$id/a_(b)"
        return listOf(
            Probe("fenced-code", "$fence html\n$code\n$fence", code = listOf(code)),
            Probe("inline-code-html", "`$code`", visible = listOf(code), images = emptyList()),
            Probe("multi-backtick-code", "`` a `$word` b ``", visible = listOf("a `$word` b")),
            Probe("code-image-literal", "`![literal_$id](./literal_$n.png)`", visible = listOf("![literal_$id](./literal_$n.png)")),
            Probe("escaped-image", "\\![escaped_$id](./escaped_$n.png)", visible = listOf("!escaped_$id"), links = listOf("https://github.com/test/readme/escaped_$n.png")),
            Probe("balanced-link", "[**$word**]($url \"title\")", visible = listOf(word), links = listOf(url)),
            Probe("balanced-image", "[![alt_$id]($url.png)](https://example.com/$id/home)", images = listOf("$url.png"), links = listOf("https://example.com/$id/home")),
            Probe("html-image-attributes", "<img alt=\"$word\" width=\"${n % 100 + 20}\" src=\"./img_$id.png\" />", images = listOf("https://raw.githubusercontent.com/test/readme/main/img_$id.png"), shape = { true }),
            Probe("unicode-entities", "U$id &#x1F680; &#128512; &amp;lt; &copy;", visible = listOf("U$id 🚀 😀 &lt; ©")),
            Probe("escaped-entity-markup", "E$id &#42;literal_$id&#42;", visible = listOf("E$id *literal_$id*")),
            Probe("hard-break", "first_$id  \nsecond_$id\\\nthird_$id", visible = listOf("first_$id\nsecond_$id\nthird_$id")),
            Probe("html-break", "before_$id<br>after_$id", visible = listOf("before_$id\nafter_$id")),
            Probe("html-paragraph-boundary", "<p>alpha_$id</p><p>beta_$id</p>", shape = { b -> b.count { it is MdBlock.Paragraph } == 2 }),
            Probe("centered-html", "<div align=\"center\">\n\ncenter_$id\n\n</div>", shape = { b -> b.any { it is MdBlock.Paragraph && it.centered } }),
            Probe("single-column-table", "| H_$id |\n| :---: |\n| V_$id |", visible = listOf("H_$id", "V_$id"), shape = { b -> b.filterIsInstance<MdBlock.Table>().singleOrNull()?.alignments == listOf(1) }),
            Probe("table-without-edge-pipes", "L_$id | R_$id\n--- | ---:\na_$id | b_$id", shape = { b -> b.filterIsInstance<MdBlock.Table>().singleOrNull()?.rows?.singleOrNull() == listOf("a_$id", "b_$id") }),
            Probe("headerless-alignment", "<table><tr><td align=\"right\">$word</td><td align=\"center\">v_$id</td></tr></table>", shape = { b -> b.filterIsInstance<MdBlock.Table>().singleOrNull()?.let { !it.hasHeader && it.alignments == listOf(2, 1) } == true }),
            Probe("table-shape", "| H_$id | J_$id |\n| --- | --- |\n| a_$id |\n| b_$id | c_$id | ignored_$id |", shape = { b -> b.filterIsInstance<MdBlock.Table>().singleOrNull()?.rows == listOf(listOf("a_$id", ""), listOf("b_$id", "c_$id")) }),
            Probe("indented-heading", "   ### head_$id ###", visible = listOf("head_$id"), shape = { b -> b.singleOrNull() is MdBlock.Heading }),
            Probe("empty-heading", "##", shape = { b -> b.singleOrNull() == MdBlock.Heading(2, "") }),
            Probe("ordered-parenthesis", "${n}) item_$id\n${n + 1}) next_$id", visible = listOf("item_$id", "next_$id"), shape = { b -> b.filterIsInstance<MdBlock.ListItem>().map { it.index } == listOf(n, n + 1) }),
            Probe("task-list", "- [x] done_$id\n- [ ] todo_$id", visible = listOf("done_$id", "todo_$id"), shape = { b -> b.filterIsInstance<MdBlock.ListItem>().map { it.task } == listOf('x', ' ') }),
            Probe("list-continuations", "- one_$id\n  continuation_$id\n- two_$id\n  tail_$id", visible = listOf("one_$id continuation_$id", "two_$id tail_$id")),
            Probe("quoted-table", "> | H_$id | V_$id |\n> | --- | --- |\n> | a_$id | b_$id |", shape = { b -> flatten(b).any { it is MdBlock.Table } }),
            Probe("nested-quote", "> outer_$id\n>\n> > nested_$id\n> >\n> > - deep_$id", visible = listOf("outer_$id", "nested_$id", "deep_$id"), shape = { b -> flatten(b).any { it is MdBlock.ListItem } }),
            Probe("relative-reference", "[label_$id][relative $id]\n\n[relative $id]: ./docs/$id.md", visible = listOf("label_$id"), links = listOf("https://github.com/test/readme/docs/$id.md")),
            Probe("reference-label-whitespace", "[label_$id][Whitespace   $id]\n\n[whitespace $id]: https://example.com/$id", visible = listOf("label_$id"), links = listOf("https://example.com/$id")),
            Probe("reference-code-protection", "`[literal_$id][ref_$id]` [link_$id][ref_$id]\n\n[ref_$id]: https://example.com/$id", visible = listOf("[literal_$id][ref_$id]", "link_$id")),
            Probe("reference-label-whitespace-preserved", "[display_$id][ref  $id]\n\n[ref  $id]: https://example.com/spaced/$id", visible = listOf("display_$id"), links = listOf("https://example.com/spaced/$id")),
            Probe("angle-email", "<user_$id@example.com>", visible = listOf("user_$id@example.com"), links = listOf("mailto:user_$id@example.com")),
            Probe("bare-url-balance", "URL$id https://example.com/$id/a_(b).", visible = listOf("URL$id $url."), links = listOf(url)),
            Probe("html-pre", "<pre><code class=\"language-html\">&lt;b&gt;$word&lt;/b&gt; &amp;copy;</code></pre>", code = listOf("<b>$word</b> &copy;")),
            Probe("nested-emphasis", "**bold_$id and *italic_$id***", visible = listOf("bold_$id and italic_$id")),
        )
    }

    /** Additional structures from round seven; earlier seeds keep their original documents. */
    private fun boundaryProbes(r: Random, id: String): List<Probe> {
        val fence = "~".repeat(r.nextInt(3, 7))
        val code = "<b>literal_$id</b> &amp; ![raw](./raw_$id.png)"
        val url = "https://example.com/$id/a_(b)"
        val levels = r.nextInt(2, 7)
        val quote = "> ".repeat(levels)
        val longText = (0 until r.nextInt(16, 41)).joinToString(" ") { "文字😀_${id}_$it" }
        return listOf(
            Probe("tilde-fence-html", "$fence html\n$code\n$fence", code = listOf(code)),
            Probe("longer-closing-fence", "````html\n$code\n``````", code = listOf(code)),
            Probe("shorter-fence-inside-code", "````html\n$code\n```\nend_$id\n````", code = listOf("$code\n```\nend_$id")),
            Probe("indented-code-html", "    $code\n    tail_$id", code = listOf("$code\ntail_$id")),
            Probe("multiline-code-span", "`` first_$id\nsecond_$id ` raw ``", visible = listOf("first_$id second_$id ` raw")),
            Probe("escaped-link-label", "[label_\\[$id\\]]($url)", visible = listOf("label_[$id]"), links = listOf(url)),
            Probe("link-destination-entities", "[query_$id](https://example.com/$id?one=1&amp;two=2)", links = listOf("https://example.com/$id?one=1&two=2")),
            Probe("reference-wrapped-image", "[![badge_$id][img_$id]][home_$id]\n\n[img_$id]: ./badge_$id.svg\n[home_$id]: $url", images = listOf("https://raw.githubusercontent.com/test/readme/main/badge_$id.svg"), links = listOf(url)),
            Probe("collapsed-reference", "[collapsed_$id][]\n\n[collapsed_$id]: $url", visible = listOf("collapsed_$id"), links = listOf(url)),
            Probe("shortcut-reference", "[shortcut_$id]\n\n[shortcut_$id]: $url", visible = listOf("shortcut_$id"), links = listOf(url)),
            Probe("first-reference-definition", "[first_$id][dup_$id]\n\n[dup_$id]: $url\n[dup_$id]: https://example.com/ignored/$id", links = listOf(url)),
            Probe("unresolved-reference", "[unknown_$id][missing_$id]", visible = listOf("[unknown_$id][missing_$id]")),
            Probe("nested-task-list", "- [X] root_$id\n  - [ ] child_$id\n    - [x] leaf_$id", visible = listOf("root_$id", "child_$id", "leaf_$id"), shape = { b -> b.filterIsInstance<MdBlock.ListItem>().map { it.level to it.task } == listOf(1 to 'x', 2 to ' ', 3 to 'x') }),
            Probe("deep-quoted-list", "${quote}depth_$id\n${quote.trimEnd()}\n${quote}- item_$id", visible = listOf("depth_$id", "item_$id"), shape = { b -> flatten(b).any { it is MdBlock.ListItem } }),
            Probe("quoted-fenced-code", "> ```html\n> $code\n> ```", code = listOf(code)),
            Probe("setext-heading", "setext_$id\n===", visible = listOf("setext_$id"), shape = { b -> b.singleOrNull() == MdBlock.Heading(1, "setext_$id") }),
            Probe("html-details-content", "<details>\n<summary>summary_$id</summary>\n\n<p>body_$id</p>\n</details>", visible = listOf("summary_$id", "body_$id")),
            Probe("html-table-inline", "<table><tr><th>H_$id</th><th>J_$id</th></tr><tr><td><strong>bold_$id</strong> <code>code_$id</code></td><td><a href=\"$url\">link_$id</a></td></tr></table>", visible = listOf("bold_$id", "code_$id", "link_$id"), links = listOf(url), shape = { b -> b.singleOrNull() is MdBlock.Table }),
            Probe("table-rich-cells", "| Text_$id | Link_$id |\n| :--- | ---: |\n| a\\|b `$id` | [**label_$id**]($url) |", visible = listOf("a|b $id", "label_$id"), links = listOf(url)),
            Probe("percent-image-dimensions", "<img src=\"./percent_$id.png\" width=\"100%\" height=\"50%\" alt=\"percent_$id\">", images = listOf("https://raw.githubusercontent.com/test/readme/main/percent_$id.png")),
            Probe("html-inline-code-entities", "<p>before_$id <code>&lt;b&gt;$id&lt;/b&gt; &amp;copy;</code> after_$id</p>", visible = listOf("before_$id <b>$id</b> &copy; after_$id")),
            Probe("strikethrough-emphasis", "~~old_$id **bold_$id**~~ and _new_${id}_", visible = listOf("old_$id bold_$id and new_$id")),
            Probe("malformed-link-literal", "[broken_$id](unclosed_$id", visible = listOf("[broken_$id](unclosed_$id")),
            Probe("long-unicode-paragraph", longText, visible = listOf(longText)),
        )
    }

    private fun flatten(blocks: List<MdBlock>): List<MdBlock> = blocks.flatMap { b ->
        listOf(b) + if (b is MdBlock.QuoteBlocks) flatten(b.blocks) else emptyList()
    }

    private fun parts(doc: ParsedDoc, blocks: List<MdBlock>): List<InlineToken> = flatten(blocks).flatMap { b ->
        val texts = when (b) {
            is MdBlock.Heading -> listOf(b.text)
            is MdBlock.Paragraph -> listOf(b.text)
            is MdBlock.Blockquote -> listOf(b.text)
            is MdBlock.Alert -> listOf(b.text)
            is MdBlock.ListItem -> listOf(b.text)
            is MdBlock.Table -> b.headers + b.rows.flatten()
            else -> emptyList()
        }
        texts.flatMap { doc.inlineParts[it].orEmpty() }
    }

    @Test(timeout = 240_000)
    fun `two thousand unique complex documents per round`() = runBlocking {
        assumeTrue("Explicit corpus workflow supplies rounds", System.getenv("POCKETHUB_CORPUS_ROUND") != null)
        val rounds = System.getenv("POCKETHUB_CORPUS_ROUND").split(',').map { it.trim().toInt() }
        val allHashes = HashSet<String>()
        val results = rounds.associateWith { round -> evaluateRound(round, allHashes) }
        if (System.getenv("POCKETHUB_CORPUS_BASELINE") != "true") {
            assertEquals("README failing rounds: $results", emptyList<Int>(), results.filterValues { !it }.keys.toList())
        }
    }

    private suspend fun evaluateRound(round: Int, allHashes: MutableSet<String>): Boolean {
        val baseline = System.getenv("POCKETHUB_CORPUS_BASELINE") == "true"
        val preparation = MarkdownPreparation()
        val hashes = HashSet<String>()
        val documents = mutableListOf<JsonObject>()
        val counts = sortedMapOf<String, Int>()
        var passed = 0
        val started = System.nanoTime()
        repeat(2000) { index ->
            val id = "r${round}d${index}"
            val r = Random(round * 1_000_003 + index * 97)
            val original = probes(r, id)
            val candidates = if (round >= 7) original + boundaryProbes(r, id) else original
            val selected = candidates.shuffled(r).take(12 + r.nextInt(9))
            val source = "# README $id\n\n" + selected.mapIndexed { j, p ->
                "## section_${id}_$j\n\n${p.source}"
            }.joinToString("\n\n")
            val hash = MessageDigest.getInstance("SHA-256").digest(source.toByteArray()).joinToString("") { "%02x".format(it) }
            check(hashes.add(hash) && allHashes.add(hash)) { "duplicate document $id" }
            val docStart = System.nanoTime()
            val doc = preparation.prepare(source, "test/readme", "main", ctx)
            val issues = mutableListOf<String>()
            val top = doc.blocks.map { it.first }
            selected.forEachIndexed { j, p ->
                val start = top.indexOfFirst { it is MdBlock.Heading && it.text == "section_${id}_$j" } + 1
                val end = top.indices.firstOrNull { it >= start && top[it] is MdBlock.Heading && (top[it] as MdBlock.Heading).text.startsWith("section_${id}_") } ?: top.size
                val blocks = if (start > 0) top.subList(start, end) else emptyList()
                val tokens = parts(doc, blocks)
                val visible = tokens.filterIsInstance<InlineToken.Text>().joinToString("\n") { it.span.text }
                val urls = tokens.flatMap { t -> when (t) {
                    is InlineToken.Text -> t.span.getStringAnnotations(LINK_TAG, 0, t.span.length).map { it.item }
                    is InlineToken.Image -> listOfNotNull(t.wrapUrl)
                } }
                val images = tokens.filterIsInstance<InlineToken.Image>().map { it.src }
                val code = flatten(blocks).filterIsInstance<MdBlock.CodeBlock>().map { it.code }
                val failures = mutableListOf<String>()
                p.visible.filterNot { visible.contains(it) }.forEach { failures += "visible:$it" }
                p.code.filterNot { it in code }.forEach { failures += "code:$it" }
                p.links.filterNot { it in urls }.forEach { failures += "link:$it" }
                p.images.filterNot { it in images }.forEach { failures += "image:$it" }
                if (p.shape?.invoke(blocks) == false) failures += "block-shape"
                if (p.name in setOf("inline-code-html", "code-image-literal", "escaped-image", "reference-code-protection") && images.isNotEmpty()) failures += "unexpected-image"
                if (p.name == "html-image-attributes" && tokens.filterIsInstance<InlineToken.Image>().none { it.alt.startsWith(wordForAlt(p.source)) && (it.hintW ?: 0) > 0 }) failures += "image-alt-or-size"
                if (failures.isNotEmpty()) {
                    counts[p.name] = (counts[p.name] ?: 0) + 1
                    issues += "${p.name}: ${failures.joinToString("; ")}"
                }
            }
            if (issues.isEmpty()) passed++
            documents += buildJsonObject {
                put("id", id); put("sha256", hash); put("source", source)
                put("milliseconds", (System.nanoTime() - docStart) / 1_000_000.0)
                put("issues", JsonArray(issues.map(::JsonPrimitive)))
                put("probes", JsonArray(selected.map { JsonPrimitive(it.name) }))
                put("blocks", JsonArray(top.map { snapshot(it, doc) }))
            }
        }
        val report = buildJsonObject {
            put("round", round); put("baseline", baseline); put("total", 2000); put("unique", hashes.size)
            put("passed", passed); put("failed", 2000 - passed)
            put("milliseconds", (System.nanoTime() - started) / 1_000_000.0)
            put("categories", buildJsonObject { counts.forEach { (k, v) -> put(k, v) } })
            put("documents", JsonArray(documents))
        }
        File("build/reports/readme-corpus").apply { mkdirs() }.resolve("round-$round.json").writeText(report.toString())
        println("README_CORPUS round=$round total=2000 unique=${hashes.size} passed=$passed failed=${2000 - passed} categories=$counts")
        return passed == 2000
    }

    private fun wordForAlt(source: String): String = source.substringAfter("alt=\"").substringBefore('"')

    private fun snapshot(block: MdBlock, doc: ParsedDoc): JsonObject = buildJsonObject {
        put("kind", block.javaClass.simpleName)
        when (block) {
            is MdBlock.CodeBlock -> { put("code", block.code); put("language", block.lang ?: "") }
            is MdBlock.QuoteBlocks -> put("children", JsonArray(block.blocks.map { snapshot(it, doc) }))
            is MdBlock.Table -> {
                put("header", block.hasHeader)
                put("alignments", JsonArray(block.alignments.map(::JsonPrimitive)))
                put("headers", JsonArray(block.headers.map { inlineSnapshot(it, doc) }))
                put("rows", JsonArray(block.rows.map { row -> JsonArray(row.map { inlineSnapshot(it, doc) }) }))
            }
            else -> {
                val text = when (block) {
                    is MdBlock.Heading -> { put("level", block.level); put("centered", block.centered); block.text }
                    is MdBlock.Paragraph -> { put("centered", block.centered); block.text }
                    is MdBlock.ListItem -> { put("level", block.level); put("ordered", block.ordered); put("index", block.index); put("task", block.task?.toString() ?: ""); block.text }
                    is MdBlock.Alert -> { put("alert", block.kind); block.text }
                    is MdBlock.Blockquote -> block.text
                    else -> ""
                }
                put("inline", inlineSnapshot(text, doc))
            }
        }
    }

    private fun inlineSnapshot(text: String, doc: ParsedDoc): JsonArray = JsonArray(doc.inlineParts[text].orEmpty().map { token -> buildJsonObject {
        when (token) {
            is InlineToken.Image -> { put("image", token.src); put("alt", token.alt); put("url", token.wrapUrl ?: ""); put("width", token.hintW ?: 0); put("height", token.hintH ?: 0) }
            is InlineToken.Text -> {
                put("text", token.span.text)
                put("links", JsonArray(token.span.getStringAnnotations(LINK_TAG, 0, token.span.length).map { a -> buildJsonObject { put("url", a.item); put("start", a.start); put("end", a.end) } }))
                put("styles", JsonArray(token.span.spanStyles.map { a -> buildJsonObject { put("style", a.item.toString()); put("start", a.start); put("end", a.end) } }))
            }
        }
    } })
}
