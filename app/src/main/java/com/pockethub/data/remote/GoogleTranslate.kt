package com.pockethub.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Multi-provider free translation client (no user API keys required).
 *
 * Providers, tried in order until one succeeds (first success wins, the
 * caller never sees which one answered — switching is invisible to the user):
 *  1. Microsoft Edge `translate/translatetext` — array batch, keeps newlines
 *     and Markdown tokens intact, currently the most reliable free endpoint
 *  2. Google `translate_a/single` (the endpoint behind translate.google.com)
 *  3. Google2 `translateHtml` — batch, shared web-client key (ported from
 *     NewTube / Kiss Translator); needs `<br>` newline and entity handling
 *  4. Lingva — open-source Google Translate proxy mirror
 *  5. MyMemory — community translation memory API
 *
 * A 429 (rate limit) or any error on one provider automatically falls through
 * to the next, so a single throttled endpoint no longer fails the whole
 * README translation.
 */
object GoogleTranslate {

    private const val CHUNK_SIZE = 4500 // safe limit per request

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000
    /** Hard ceiling for the whole translation so the UI can never spin forever. */
    private const val OVERALL_TIMEOUT_MS = 45_000L
    /** Max concurrent chunk requests (keeps us friendly to the free endpoints). */
    private const val MAX_CONCURRENT = 4
    /** Delay before retrying a rate-limited provider once, per chunk attempt. */
    private const val RATE_LIMIT_RETRY_DELAY_MS = 800L

    /** MyMemory: hard cap on URL-encoded q param (bytes after percent-encoding). */
    private const val MAX_ENCODED_QUERY = 1800

    /** Microsoft Edge free tier rejects long single entries. */
    private const val MS_MAX_CHARS = 4000
    /** Google2 translateHtml free tier rejects long single entries. */
    private const val GOOGLE2_MAX_CHARS = 4000

    /**
     * Translate [text] into [targetLang] (e.g. "zh-CN", "en").
     *
     * Chunks are translated **concurrently** (capped at [MAX_CONCURRENT]) and the
     * whole operation is bounded by [OVERALL_TIMEOUT_MS]. Throws [IOException] on
     * total failure of every provider so the caller can surface it instead of
     * silently showing the original text.
     */
    suspend fun translate(text: String, targetLang: String): String {
        if (text.isBlank()) return text
        val protected = protectMarkdown(text)
        val translated = withContext(Dispatchers.IO) {
            try {
                withTimeout(OVERALL_TIMEOUT_MS) {
                    val chunks = splitIntoChunks(protected.text)
                    if (chunks.size == 1) {
                        translateChunk(chunks[0], targetLang)
                    } else {
                        val semaphore = Semaphore(MAX_CONCURRENT)
                        coroutineScope {
                            chunks.map { chunk ->
                                async {
                                    semaphore.withPermit { translateChunk(chunk, targetLang) }
                                }
                            }.awaitAll()
                        }.joinToString("")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                throw IOException("Translation timed out — check your network and retry")
            }
        }
        return protected.restore(translated)
    }

    internal data class ProtectedMarkdown(val text: String, private val tokens: List<Pair<String, String>>) {
        fun restore(translated: String): String = tokens.fold(translated) { value, (token, original) ->
            value.replace(token, original, ignoreCase = true)
        }
    }

    /**
     * Keep Markdown structure byte-for-byte stable while letting prose translate:
     * fenced code blocks, table separator rows, link/image destinations, inline
     * code and HTML tags become opaque tokens. Heading text, list items and
     * table cell contents are left visible to the translator.
     */
    internal fun protectMarkdown(markdown: String): ProtectedMarkdown {
        val patterns = listOf(
            // 1. Fenced code blocks (``` or ~~~): the whole block, fences included.
            Regex("(?m)^ {0,3}(`{3,}|~{3,})[^\\n]*\\n(?:.*\\n)*?^ {0,3}\\1[`~]*[ \\t]*$"),
            // 2. Table separator rows: | --- | :---: |.
            Regex("(?m)^ {0,3}\\|?[ \\t]*:?-{3,}:?[ \\t]*(\\|[ \\t]*:?-{3,}:?[ \\t]*)+\\|?[ \\t]*\\r?$"),
            // 3. Link / image destinations "(url "title")" and autolinks, so the
            //    link label itself still translates.
            Regex("\\]\\([^)\\n]*\\)|<https?://[^>\\s]+>"),
            // 4. Inline code spans and HTML tags (both inline and block).
            Regex("`+[^`\\n]*`+|</?[a-zA-Z][^<>]*>"),
        )
        // Earlier patterns win overlaps (a fence swallows the inline code it
        // contains); ranges are sorted so output order matches the source.
        val ranges = mutableListOf<IntRange>()
        for (pattern in patterns) {
            for (match in pattern.findAll(markdown)) {
                if (ranges.none { it.first <= match.range.last && match.range.first <= it.last }) {
                    ranges += match.range
                }
            }
        }
        ranges.sortBy { it.first }

        val protected = mutableListOf<Pair<String, String>>()
        val output = StringBuilder()
        var cursor = 0
        for (range in ranges) {
            output.append(markdown, cursor, range.first)
            val token = "ZXQKEEP${protected.size}QXZ"
            protected += token to markdown.substring(range.first, range.last + 1)
            output.append(token)
            cursor = range.last + 1
        }
        output.append(markdown, cursor, markdown.length)
        return ProtectedMarkdown(output.toString(), protected)
    }

    /**
     * Simple language detection: returns "zh" if >20% of non-whitespace chars
     * are CJK, otherwise "en".  Good enough for README content.
     */
    fun detectLanguage(text: String): String {
        val chars = text.filter { !it.isWhitespace() }
        if (chars.isEmpty()) return "en"
        val cjkCount = chars.count { ch ->
            val code = ch.code
            (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF) ||
                (code in 0x20000..0x2A6DF) || (code in 0xF900..0xFAFF)
        }
        return if (cjkCount.toFloat() / chars.length > 0.2f) "zh" else "en"
    }

    // ── internals ──────────────────────────────────────────────

    /**
     * Try one provider on [text]. If the provider's [TranslationProvider.maxChars]
     * limit is exceeded, re-split just for that provider and translate the
     * sub-chunks (still concurrently capped). This lets small-limit providers
     * (e.g. MyMemory) join the fallback chain even for large chunks instead of
     * failing fast.
     */
    private suspend fun translateWithProvider(
        provider: TranslationProvider,
        text: String,
        sourceLang: String,
        targetLang: String,
    ): String {
        if (text.length <= provider.maxChars) return provider.translate(text, sourceLang, targetLang)
        // Provider limit exceeded — re-split just for it. Sub-chunks are translated
        // concurrently (capped) and joined in order.
        val subChunks = splitIntoChunks(text, provider.maxChars)
        return coroutineScope {
            val semaphore = Semaphore(MAX_CONCURRENT)
            subChunks.map { sub ->
                async {
                    semaphore.withPermit { provider.translate(sub, sourceLang, targetLang) }
                }
            }.awaitAll().joinToString("")
        }
    }

    private suspend fun translateChunk(text: String, targetLang: String): String {
        val sl = detectLanguage(text)
        // If already in target language, skip
        if ((targetLang.startsWith("zh") && sl == "zh") ||
            (targetLang == "en" && sl == "en")
        ) {
            return text
        }

        var lastError: Exception? = null
        for (provider in providers) {
            try {
                return translateWithProvider(provider, text, sl, targetLang)
            } catch (e: RateLimitException) {
                // Throttled: brief backoff then fall through to the next provider.
                lastError = e
                runCatching { Thread.sleep(RATE_LIMIT_RETRY_DELAY_MS) }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("All translation providers failed")
    }

    /** Ordered fallback chain — first success wins. Microsoft first: it keeps
     *  newlines and Markdown tokens byte-stable, which the old Google default
     *  frequently mangled (the "translation keeps failing" reports). */
    internal val providers: List<TranslationProvider> = listOf(
        MicrosoftProvider,
        GoogleProvider,
        Google2Provider,
        LingvaProvider("https://lingva.ml"),
        LingvaProvider("https://lingva.garudalinux.org"),
        MyMemoryProvider,
    )

    private class RateLimitException(message: String) : IOException(message)

    internal interface TranslationProvider {
        fun translate(text: String, sourceLang: String, targetLang: String): String

        /** Max chars this provider accepts in one request (used for adaptive splitting). */
        val maxChars: Int get() = Int.MAX_VALUE
    }

    /** Normalize "zh-CN"/"zh-TW" style codes for providers expecting bare "zh". */
    private fun baseCode(lang: String): String = lang.substringBefore('-')

    /** Minimal POST helper shared by the JSON providers. Throws via [errorFor] on non-200. */
    private inline fun httpPost(
        url: URL,
        contentType: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        errorFor: (Int) -> Exception,
    ): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
            setRequestProperty("Content-Type", contentType)
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            doOutput = true
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code == 200) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                throw errorFor(code)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun isRateLimit(code: Int) = code == 429 || code == 503

    /**
     * Microsoft Edge built-in translator's internal endpoint. Accepts a JSON
     * array of strings and returns one result per entry, in order — so a
     * whole chunk goes out as a single request. No account or key needed.
     */
    private object MicrosoftProvider : TranslationProvider {
        override val maxChars: Int get() = MS_MAX_CHARS

        override fun translate(text: String, sourceLang: String, targetLang: String): String {
            val body = JSONArray().put(text).toString()
            val url = URL("https://edge.microsoft.com/translate/translatetext?from=&to=$targetLang&isEnterpriseClient=false")
            val raw = httpPost(url, "application/json", body) { code ->
                if (isRateLimit(code)) RateLimitException("Microsoft translate HTTP $code")
                else IOException("Microsoft translate HTTP $code")
            }
            val arr = JSONArray(raw)
            if (arr.length() != 1) throw IOException("Microsoft translate returned ${arr.length()} results, expected 1")
            return arr.getJSONObject(0).getJSONArray("translations").getJSONObject(0).getString("text")
        }
    }

    /**
     * Google2 `translateHtml` — batch-capable endpoint behind the Google
     * Translate web client, called with the public shared web-client key that
     * Kiss Translator / NewTube ship in their open-source presets. It is an
     * HTML mode: newlines must be sent as `<br>` (plain `\n` is dropped) and
     * `<`, `>`, `&` come back as entities, which we undo before restoring the
     * Markdown tokens. The key is shared by many clients and may be throttled
     * at any time, so this provider never sits first in the chain.
     */
    private object Google2Provider : TranslationProvider {
        private const val ENDPOINT = "https://translate-pa.googleapis.com/v1/translateHtml"
        /** Public shared web-client key from fishjar/kiss-translator `presets.js` (OPT_TRANS_GOOGLE_2). */
        private const val API_KEY = "AIzaSyATBXajvzQLTDHEQbcpq0Ihe0vWDHmO520"

        override val maxChars: Int get() = GOOGLE2_MAX_CHARS

        override fun translate(text: String, sourceLang: String, targetLang: String): String {
            val html = text.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "<br>")
            val payload = JSONArray()
                .put(JSONArray().put(JSONArray().put(html)).put("auto").put(targetLang))
                .put("wt_lib")
            val raw = httpPost(
                URL(ENDPOINT), "application/json+protobuf", payload.toString(),
                headers = mapOf("X-Goog-API-Key" to API_KEY),
            ) { code ->
                if (isRateLimit(code)) RateLimitException("Google2 translate HTTP $code")
                else IOException("Google2 translate HTTP $code")
            }
            val arr = JSONArray(raw)
            val translations = arr.optJSONArray(0) ?: throw IOException("Google2 translate: missing translations array")
            if (translations.length() != 1) throw IOException("Google2 translate returned ${translations.length()} results, expected 1")
            val translated = translations.getString(0)
            if (translated.isBlank()) throw IOException("Google2 translate returned empty text")
            return decodeEntities(translated.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n"))
        }

        /** Undo the HTML entities translateHtml emits for characters that are Markdown-significant. */
        internal fun decodeEntities(s: String): String = s
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
    }

    /** Google's official-ish web endpoint: GET /translate_a/single?client=gtx&… */
    private object GoogleProvider : TranslationProvider {
        override val maxChars: Int get() = 4500

        override fun translate(text: String, sourceLang: String, targetLang: String): String {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sourceLang&tl=$targetLang&dt=t&q=$encoded")
            val body = httpGet(url) { code ->
                if (code == 429 || code == 503) throw RateLimitException("Google translate HTTP $code")
                IOException("Google translate HTTP $code")
            }
            // Response: [[["translated","original",…],…], …]
            val arr = JSONArray(body)
            val segments = arr.getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                sb.append(segments.getJSONArray(i).getString(0))
            }
            return sb.toString()
        }
    }

    /**
     * Lingva — open-source Google Translate front-end with a clean JSON API:
     * GET {host}/api/v1/{source}/{target}/{query}
     * Multiple public mirrors exist; each instance is tried independently.
     */
    private class LingvaProvider(private val host: String) : TranslationProvider {
        /** URL-path based API — long encoded payloads risk 4xx on mirrors. */
        override val maxChars: Int get() = 1800

        override fun translate(text: String, sourceLang: String, targetLang: String): String {
            val path = URLEncoder.encode(text, "UTF-8")
                .replace("+", "%20")
            val url = URL("$host/api/v1/$sourceLang/${baseCode(targetLang)}/$path")
            val body = httpGet(url) { code ->
                if (code == 429 || code == 503) RateLimitException("Lingva HTTP $code")
                else IOException("Lingva ($host) HTTP $code")
            }
            // Response: {"translation": "…", …}
            return JSONObject(body).getString("translation")
        }
    }

    /**
     * MyMemory translation memory: GET /get?q=…&langpair=src|tgt
     * Free anonymous tier (~5k chars/day per IP); fine as an occasional fallback.
     * Chunks over its [maxChars] limit are re-split upstream, so every request
     * it receives is within budget.
     */
    private object MyMemoryProvider : TranslationProvider {
        // Free anonymous tier rejects long queries. The real constraint is the
        // URL-encoded query length — CJK chars expand ~9x under UTF-8
        // percent-encoding, so we budget in encoded bytes, not raw chars.
        override val maxChars: Int get() = 450

        override fun translate(text: String, sourceLang: String, targetLang: String): String {
            val q = URLEncoder.encode(text, "UTF-8")
            check(q.length <= MAX_ENCODED_QUERY) { "encoded query too large: ${q.length}" }
            val pair = "${baseCode(sourceLang)}|${baseCode(targetLang)}"
            val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=$pair")
            val body = httpGet(url) { code ->
                if (code == 429) RateLimitException("MyMemory HTTP $code")
                else IOException("MyMemory HTTP $code")
            }
            val obj = JSONObject(body)
            val status = obj.optInt("responseStatus", 500)
            if (status != 200) throw IOException("MyMemory status $status")
            return obj.getJSONObject("responseData").getString("translatedText")
        }
    }

    /** Minimal GET helper shared by all providers. Throws via [errorFor] on non-200. */
    private inline fun httpGet(url: URL, errorFor: (Int) -> Exception): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
        }
        return try {
            val code = conn.responseCode
            if (code == 200) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                throw errorFor(code)
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Split [text] into chunks of at most [limit] characters.
     *
     * Text is decomposed into atomic units (paragraphs, then lines, then
     * hard-split runs for oversized lines) that keep their leading separators,
     * then greedily packed into chunks. Joining the returned chunks back with
     * "" therefore reconstructs the original layout — no blank lines lost at
     * chunk boundaries.
     */
    private fun splitIntoChunks(text: String, limit: Int = CHUNK_SIZE): List<String> {
        if (text.length <= limit) return listOf(text)

        val units = mutableListOf<String>()
        val paragraphs = text.split("\n\n")
        for ((pi, para) in paragraphs.withIndex()) {
            val paraPrefix = if (pi == 0) "" else "\n\n"
            if (paraPrefix.length + para.length <= limit) {
                units.add(paraPrefix + para)
                continue
            }
            val lines = para.split("\n")
            for ((li, line) in lines.withIndex()) {
                val prefix = if (li == 0) paraPrefix else "\n"
                var rest = prefix + line
                if (rest.length <= limit) {
                    units.add(rest)
                    continue
                }
                // Oversized single line: hard-split at word boundaries.
                while (rest.length > limit) {
                    val breakAt = rest.lastIndexOf(' ', limit)
                    if (breakAt > 0) {
                        // Keep the separating space on the left chunk so joining
                        // the pieces back reconstructs the original text.
                        units.add(rest.substring(0, breakAt + 1))
                        rest = rest.substring(breakAt + 1)
                    } else {
                        units.add(rest.substring(0, limit))
                        rest = rest.substring(limit)
                    }
                }
                if (rest.isNotEmpty()) units.add(rest)
            }
        }

        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (unit in units) {
            if (current.isNotEmpty() && current.length + unit.length > limit) {
                chunks.add(current.toString())
                current.setLength(0)
            }
            current.append(unit)
        }
        if (current.isNotEmpty()) chunks.add(current.toString())
        return chunks
    }
}
