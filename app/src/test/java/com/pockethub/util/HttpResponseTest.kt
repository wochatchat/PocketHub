package com.pockethub.util

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class HttpResponseTest {
    private val request = Request.Builder().url("https://example.test/log").build()

    private fun client(body: ResponseBody, code: Int = 200) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("test").body(body).build()
        }.build()

    @Test
    fun `bounded reads preserve unicode and stop at the character limit`() = runBlocking {
        val text = "日志😀build".repeat(100_000)
        assertEquals(text.take(1001), client(text.toResponseBody()).getCappedText(request, 1001))
    }

    @Test
    fun `unsuccessful downloads return no preview`() = runBlocking {
        assertNull(client("expired".toResponseBody(), 404).getCappedText(request))
    }

    @Test
    fun `body read failures reach the caller and close the response`() = runBlocking {
        var closed = false
        val source = object : Source {
            override fun read(sink: okio.Buffer, byteCount: Long): Long = throw IOException("broken log stream")
            override fun timeout() = Timeout.NONE
            override fun close() { closed = true }
        }.buffer()
        val body = object : ResponseBody() {
            override fun contentType(): MediaType? = null
            override fun contentLength() = -1L
            override fun source(): BufferedSource = source
        }
        try {
            client(body).getCappedText(request)
            fail("Expected stream failure")
        } catch (e: IOException) {
            assertEquals("broken log stream", e.message)
        }
        assertTrue(closed)
    }
}
