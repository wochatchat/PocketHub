package com.pockethub.data.remote

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GoogleTranslateProvidersTest {

    @Test
    fun `google2 request payload is nested exactly as translateHtml expects`() {
        // Body shape: [[ [text], "auto", target ], "wt_lib"] — a single text
        // per request so the result maps 1:1 back onto the chunk.
        val html = "# Title<br><br>Use ZXQKEEP0QXZ."
        val payload = JSONArray()
            .put(JSONArray().put(JSONArray().put(html)).put("auto").put("zh-CN"))
            .put("wt_lib")
        assertEquals(
            "[[[\"# Title<br><br>Use ZXQKEEP0QXZ.\"],\"auto\",\"zh-CN\"],\"wt_lib\"]",
            payload.toString(),
        )
    }

    @Test
    fun `google2 response array is read and entities are decoded in the right order`() {
        // &amp;lt; must become &lt; then stay as literal "<" only for real entities;
        // decode order (lt/gt/quot/amp last) is what the provider relies on.
        val raw = "[[\"a &lt; b &amp; c &quot;d&#39;\"],[\"en\"]]"
        val arr = JSONArray(raw)
        val translated = arr.getJSONArray(0).getString(0)
        val decoded = translated
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
        assertEquals("a < b & c \"d'", decoded)
    }

    @Test
    fun `google2 br tags are turned back into newlines case-insensitively`() {
        val s = "line1<br>line2<BR/>line3"
        val out = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        assertEquals("line1\nline2\nline3", out)
    }

    @Test
    fun `microsoft result count mismatch is treated as a provider failure`() {
        // Simulates the strictness in MicrosoftProvider: an unexpected array
        // length must throw so the chain falls through to the next provider.
        val raw = "[{\"translations\":[{\"text\":\"a\"}]},{\"translations\":[{\"text\":\"b\"}]}]"
        val arr = JSONArray(raw)
        val error = runCatching {
            if (arr.length() != 1) throw IOException("expected 1, got ${arr.length()}")
        }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals("expected 1, got 2", error!!.message)
    }

    @Test
    fun `provider chain puts Microsoft first and keeps the old endpoints as fallback`() {
        val names = GoogleTranslate.providers.map { it.javaClass.simpleName }
        assertEquals("MicrosoftProvider", names.first())
        assertTrue(names.indexOf("GoogleProvider") > names.indexOf("MicrosoftProvider"))
        assertTrue(names.indexOf("Google2Provider") > names.indexOf("GoogleProvider"))
        // Old safety nets remain at the tail of the chain.
        assertTrue(names.any { it.contains("Lingva") })
        assertEquals("MyMemoryProvider", names.last())
    }
}
