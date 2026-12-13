package com.pockethub.di

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.TimeUnit

class ImageNetworkTest {
    @Test
    fun `image client inherits public DNS follows redirects and sends no API credentials`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/picture.png"))
            server.enqueue(MockResponse().setBody("image"))
            val lookups = mutableListOf<String>()
            val publicClient = OkHttpClient.Builder().dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    lookups += hostname
                    return listOf(InetAddress.getByName("127.0.0.1"))
                }
            }).build()
            val client = imageHttpClient(publicClient)
            val url = server.url("/redirect").newBuilder().host("images.example.test").build()
            client.newCall(Request.Builder().url(url).build()).execute().use { assertEquals("image", it.body!!.string()) }
            assertEquals(listOf("images.example.test"), lookups)
            assertSame(publicClient.dns, client.dns)
            assertEquals(35_000, client.callTimeoutMillis)
            repeat(2) { assertNull(server.takeRequest(1, TimeUnit.SECONDS)!!.getHeader("Authorization")) }
        }
    }

    @Test
    fun `temporary server error retries once and returns the real image response`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setBody("temporary"))
            server.enqueue(MockResponse().setBody("image"))
            val client = imageHttpClient(OkHttpClient())
            client.newCall(Request.Builder().url(server.url("/image")).build()).execute().use {
                assertEquals(200, it.code)
                assertEquals("image", it.body!!.string())
            }
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `persistent server errors stop after two requests`() {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setResponseCode(502)) }
            val client = imageHttpClient(OkHttpClient())
            client.newCall(Request.Builder().url(server.url("/image")).build()).execute().use { assertEquals(502, it.code) }
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `permanent failures rate limits and retry after never loop`() {
        MockWebServer().use { server ->
            val client = imageHttpClient(OkHttpClient())
            for (code in listOf(401, 403, 404, 429, 503)) {
                val response = MockResponse().setResponseCode(code)
                if (code == 503) response.addHeader("Retry-After", "30")
                server.enqueue(response)
                client.newCall(Request.Builder().url(server.url("/image-$code")).build()).execute().use { assertEquals(code, it.code) }
            }
            assertEquals(5, server.requestCount)
        }
    }
}
