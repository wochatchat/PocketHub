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
            client.newCall(Request.Builder().url(server.url("/image").newBuilder().host("127.0.0.1").build()).build()).execute().use {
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
            client.newCall(Request.Builder().url(server.url("/image").newBuilder().host("127.0.0.1").build()).build()).execute().use { assertEquals(502, it.code) }
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `a socket timeout retries once and recovers the actual response`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))
            server.enqueue(MockResponse().setBody("image"))
            val client = imageHttpClient(OkHttpClient()).newBuilder()
                .readTimeout(150, TimeUnit.MILLISECONDS).retryOnConnectionFailure(false).build()
            client.newCall(Request.Builder().url(server.url("/image").newBuilder().host("127.0.0.1").build()).build()).execute().use {
                assertEquals("image", it.body!!.string())
            }
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `persistent socket timeouts stop after two requests`() {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE)) }
            val client = imageHttpClient(OkHttpClient()).newBuilder()
                .readTimeout(150, TimeUnit.MILLISECONDS).retryOnConnectionFailure(false).build()
            assertThrows(java.net.SocketTimeoutException::class.java) {
                client.newCall(Request.Builder().url(server.url("/image").newBuilder().host("127.0.0.1").build()).build()).execute().close()
            }
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `total call timeout and explicit cancellation never start another request`() {
        for (cancel in listOf(false, true)) {
            MockWebServer().use { server ->
                val dispatched = java.util.concurrent.CountDownLatch(1)
                server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                    override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                        dispatched.countDown()
                        return MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE)
                    }
                }
                val client = imageHttpClient(OkHttpClient()).newBuilder()
                    .callTimeout(if (cancel) 3_000L else 250L, TimeUnit.MILLISECONDS)
                    .retryOnConnectionFailure(false).build()
                val call = client.newCall(Request.Builder().url(server.url("/image").newBuilder().host("127.0.0.1").build()).build())
                val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
                try {
                    val outcome = executor.submit<java.io.IOException?> {
                        try { call.execute().close(); null } catch (error: java.io.IOException) { error }
                    }
                    assertTrue(dispatched.await(2, TimeUnit.SECONDS))
                    if (cancel) call.cancel()
                    assertNotNull(outcome.get(4, TimeUnit.SECONDS))
                    assertTrue(call.isCanceled())
                    assertEquals(1, server.requestCount)
                } finally {
                    call.cancel()
                    executor.shutdownNow()
                }
            }
        }
    }

    @Test
    fun `an interrupted IO operation does not retry`() {
        var attempts = 0
        val client = imageHttpClient(OkHttpClient()).newBuilder().addInterceptor {
            attempts++
            throw java.io.InterruptedIOException("interrupted")
        }.build()
        assertThrows(java.io.InterruptedIOException::class.java) {
            client.newCall(Request.Builder().url("https://example.test/image").build()).execute().close()
        }
        assertEquals(1, attempts)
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
