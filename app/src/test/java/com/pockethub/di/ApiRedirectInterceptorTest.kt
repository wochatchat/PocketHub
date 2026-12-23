package com.pockethub.di

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ApiRedirectInterceptorTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        client = OkHttpClient.Builder().followRedirects(false).addInterceptor(ApiRedirectInterceptor()).build()
    }

    @After fun tearDown() = server.shutdown()

    @Test fun `same-origin 301 is followed like a renamed repository`() {
        server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "/repositories/1257186289/contents"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        val response = client.newCall(Request.Builder().url(server.url("/repos/XxHuberrr/Mineradio/contents")).build()).execute()

        assertEquals(200, response.code)
        assertEquals("[]", response.body!!.string())
        assertEquals("/repos/XxHuberrr/Mineradio/contents", server.takeRequest().path)
        assertEquals("/repositories/1257186289/contents", server.takeRequest().path)
    }

    @Test fun `cross-origin redirect is left for the caller`() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "https://signed.example.com/blob"))

        val response = client.newCall(Request.Builder().url(server.url("/logs")).build()).execute()

        assertEquals(302, response.code)
        assertEquals(1, server.requestCount)
    }

    @Test fun `redirect chains stop at the hop limit`() {
        repeat(5) { server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "/loop")) }
        val response = client.newCall(Request.Builder().url(server.url("/loop")).build()).execute()
        assertEquals(301, response.code)
        assertEquals(4, server.requestCount) // initial + MAX_HOPS
    }
}
