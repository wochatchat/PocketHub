package com.pockethub.data.remote.feed

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class TrendshiftParsingTest {
    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var api: TrendshiftApi

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        api = TrendshiftApi(json, okhttp3.Dns.SYSTEM)
        api.baseUrl = server.url("/api/").toString()
    }

    @After fun tearDown() { server.shutdown() }

    @Test
    fun `recommendations decode and unknown fields are ignored`() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setBody(RECOMMENDATIONS))
        val rows = api.recommendations(TrendshiftPeriod.WEEKLY, null)!!
        assertEquals(1, rows.size)
        val r = rows.first()
        assertEquals("uumit-ai/dsh-uumit-remote", r.full_name)
        assertEquals("uumit-ai", r.owner)
        assertEquals("dsh-uumit-remote", r.repository)
        assertEquals(582, r.repositoryStarsGained)
        assertEquals(389545, r.repository_id)
        // ?language= is URL-encoded
        val path = server.takeRequest(2, TimeUnit.SECONDS)!!.path!!
        assertEquals("/api/recommendations/weekly", path)
    }

    @Test
    fun `language filter is encoded into the query`() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setBody("[]"))
        api.recommendations(TrendshiftPeriod.DAILY, "C++")
        val path = server.takeRequest(2, TimeUnit.SECONDS)!!.path!!
        assertEquals("/api/recommendations/daily?language=C%2B%2B", path)
    }

    @Test
    fun `repository detail decodes nested momentum and also_like`() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setBody(DETAIL))
        val d = api.repository(389545)!!
        assertEquals("uumit-ai/dsh-uumit-remote", d.full_name)
        assertEquals(26, d.momentum!!.daily_activities.size)
        assertNull(d.contributors)
        assertEquals(1, d.achievements!!.github_trending_first!!.rank)
        assertEquals("Oct 28, 2026", d.achievements!!.github_trending_first!!.date)
        val also = d.also_like.first()
        assertEquals("amantus-ai/vibetunnel", also.full_name)
        assertEquals("4.7k", also.displayStars())
        assertEquals(4700, also.starCount())
    }

    @Test
    fun `contributors accepts a formatted string`() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setBody("""{"id":1,"contributors":"2,390"}"""))
        assertEquals(2390, api.repository(1)!!.contributors)
        server.enqueue(MockResponse().setBody("""{"id":1,"contributors":"n/a"}"""))
        assertNull(api.repository(1)!!.contributors)
    }

    @Test
    fun `social mention id accepts a json number or a string`() = kotlinx.coroutines.runBlocking {
        // The live API sends `id` as a number while the model declared String.
        server.enqueue(
            MockResponse().setBody(
                """{"id":1,"social_mentions":{"data":[{"id":1234567890,"platform":"x","link":"https://x.com/a"}]}}""",
            ),
        )
        assertEquals("1234567890", api.repository(1)!!.social_mentions!!.data.single().id)

        server.enqueue(
            MockResponse().setBody(
                """{"id":1,"social_mentions":{"data":[{"id":"1234567890","platform":"x","link":"https://x.com/a"}]}}""",
            ),
        )
        assertEquals("1234567890", api.repository(1)!!.social_mentions!!.data.single().id)
    }

    @Test
    fun `non-2xx yields null instead of throwing`() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        assertNull(api.repository(1))
    }

    @Test
    fun `also_like count parser handles numbers, k, m and junk`() {
        assertEquals(131, TrendshiftAlsoLike.parseCount("131"))
        assertEquals(1100, TrendshiftAlsoLike.parseCount("1.1k"))
        assertEquals(1200000, TrendshiftAlsoLike.parseCount("1.2M"))
        assertEquals(1500, TrendshiftAlsoLike.parseCount("+1,500"))
        assertNull(TrendshiftAlsoLike.parseCount("many"))
        assertNull(TrendshiftAlsoLike.parseCount(null))
    }

    @Test
    fun `period ids round trip and unknown falls back to daily`() {
        assertEquals(TrendshiftPeriod.MONTHLY, TrendshiftPeriod.fromId("monthly"))
        assertEquals(TrendshiftPeriod.DAILY, TrendshiftPeriod.fromId("nope"))
        assertEquals(TrendshiftPeriod.DAILY, TrendshiftPeriod.fromId(null))
    }

    @Test
    fun `persisted OSS_INSIGHT id resolves to the FEATURED default`() {
        // Old installs saved "OSS_INSIGHT" for the Featured tab. The option no
        // longer exists, so FeedSourceOption.fromId can never return it, and
        // FeedSourceRepository.readConfig falls back to the tab default.
        assertEquals(FeedSourceOption.TRENDSHIFT, FeedSourceOption.defaultsFor(FeedTab.FEATURED))
        assertEquals(
            listOf("TRENDSHIFT", "HACKER_NEWS_SHOWHN", "NPM_REGISTRY"),
            FeedSourceOption.optionsFor(FeedTab.FEATURED).map { it.id },
        )
        assertEquals(false, FeedSourceOption.optionsFor(FeedTab.FEATURED).any { it.id == "OSS_INSIGHT" })
    }

    private companion object {
        val RECOMMENDATIONS = """
            [{"rank":1,"score":4656,"full_name":"uumit-ai/dsh-uumit-remote","language":"JavaScript",
              "repository_id":389545,"repository_description":null,"repository_stars":1802,"repository_forks":15,
              "repository_stars_gained":582,"repository_forks_gained":0,
              "tags":[{"id":3,"name":"ai-agent","display_name":"AI agent","slug":"ai-agent"}],
              "social_mention_platforms":["x","hackernews","reddit"],"like_count":27,"bookmark_count":13}]
        """.trimIndent()
        val DETAIL = """
            {"id":389545,"full_name":"uumit-ai/dsh-uumit-remote","description":null,
             "github_url":"https://github.com/uumit-ai/dsh-uumit-remote","language":"JavaScript","license":"MIT License",
             "stars":1802,"forks":15,"contributors":null,"likes":0,"bookmarks":0,
             "momentum":{"daily_activities":[${(1..26).joinToString(",") { """{"date":"2026-11-%02dT00:00:00Z","stars":0,"forks":0,"merged_prs":0}""".format(it) }}],
                         "monthly_activities":[{"year":2026,"month":12,"stars":1526,"forks":0,"merged_prs":0}],
                         "trendshift_placements":[{"date":"2026-12-24T00:00:00Z","rank":1}]},
             "github_trending_history":[{"trending_language":"JavaScript","trend_date":"2026-12-24","rank":3}],
             "achievements":{"count":2,"github_trending_first":{"rank":1,"date":"Oct 28, 2026"},"trendshift_lists":"daily","trendshift_badges":[{"timeframe":"daily","language":"Dart","label":"#1 Dart Repository Of The Day"}]},
             "social_mentions":{"data":[{"id":"2038851","platform":"x","title":"hello","link":"https://x.com/a","url":null,"author_handle":"someone","posted_at":"2026-12-19T10:00:00Z","content":"great repo"}],"next_cursor":null},
             "also_like":[{"repository_id":16700,"full_name":"amantus-ai/vibetunnel","language":"TypeScript","language_color":"#3178c6",
                           "description":"desc","stars":"4.7k","forks":"356","likes":0,"bookmarks":0}]}
        """.trimIndent()
    }
}
