package com.pockethub.data.remote.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Default Trendshift API base — user-overridable in Settings → Feed sources. */
const val TREDSHIFT_DEFAULT_BASE_URL = "https://trendshift.hippo.ccwu.cc/api/"

private const val TREDSHIFT_USER_AGENT = "PocketHub/1.0 (Android; +https://github.com/wochatchat/PocketHub)"

/**
 * Read-only client for the Trendshift public API.
 *
 * Uses its own OkHttp client so requests never carry the GitHub token, same
 * as the other third-party sources in [FeedSourceService].
 */
@Singleton
class TrendshiftApi @Inject constructor(
    private val json: Json,
    dns: okhttp3.Dns,
) {
    /** Per-call base URL — set by [TrendshiftRepository] from the saved config. */
    @Volatile internal var baseUrl: String = TREDSHIFT_DEFAULT_BASE_URL

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .dns(dns)
        .build()

    /** GET a JSON document, or null on any transport / non-2xx failure. */
    private suspend fun get(path: String): String? = withContext(Dispatchers.IO) {
        val url = baseUrl.trimEnd('/') + "/" + path
        try {
            val req = Request.Builder().url(url)
                .header("User-Agent", TREDSHIFT_USER_AGENT)
                .header("Accept", "application/json")
                .build()
            val resp = client.newCall(req).execute()
            if (!resp.isSuccessful) { resp.close(); return@withContext null }
            resp.body?.string()
        } catch (_: Exception) { null }
    }

    /**
     * [dateKey] is the persisted window key (see [TrendshiftDateKey]); blank
     * asks the server for the current window. The API shape differs per
     * period: daily takes `date`, weekly `year`+`week`, monthly
     * `year`+`month`, yearly `year`.
     */
    suspend fun recommendations(
        period: TrendshiftPeriod,
        language: String?,
        dateKey: String = "",
    ): List<TrendshiftRankItem>? {
        val params = ArrayList<String>(2)
        appendTrendshiftDateParams(period, dateKey, params)
        if (!language.isNullOrBlank()) params.add("language=" + enc(language))
        val q = if (params.isEmpty()) "" else "?" + params.joinToString("&")
        val body = get("recommendations/" + period.path + q) ?: return null
        return runCatching { json.decodeFromString<List<TrendshiftRankItem>>(body) }.getOrNull()
    }

    private fun enc(v: String): String = java.net.URLEncoder.encode(v, "UTF-8")

    suspend fun repository(id: Int): TrendshiftRepoDetail? {
        val body = get("repositories/$id") ?: return null
        return runCatching { json.decodeFromString<TrendshiftRepoDetail>(body) }.getOrNull()
    }

    suspend fun languages(): List<String>? {
        val body = get("languages") ?: return null
        return runCatching { json.decodeFromString<TrendshiftLanguages>(body).languages }.getOrNull()
    }
}
