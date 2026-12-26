package com.pockethub.data.remote.feed

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Period + language that shape a Trendshift recommendations request. */
data class TrendshiftFilters(
    val period: TrendshiftPeriod = TrendshiftPeriod.DAILY,
    val language: String = "",
    /** Persisted window key, e.g. "2026-12-24" / "2026-W52" / "2026-12" / "2026"; blank = now. */
    val dateKey: String = "",
)

/**
 * Facade over [TrendshiftApi] that resolves the effective base URL and
 * filters from the persisted FEATURED config before each call.
 */
@Singleton
class TrendshiftRepository @Inject constructor(
    private val api: TrendshiftApi,
    private val sources: FeedSourceRepository,
) {
    /** Effective base URL (custom override wins over the built-in default). */
    fun baseUrl(): Flow<String> = sources.configFlow(FeedTab.FEATURED).map { cfg ->
        cfg.customBaseUrl.trim().ifEmpty { FeedSourceOption.TRENDSHIFT.defaultBaseUrl }
    }

    /** Current period + language, derived from the FEATURED config. */
    fun filters(): Flow<TrendshiftFilters> = sources.configFlow(FeedTab.FEATURED).map { cfg ->
        TrendshiftFilters(
            period = TrendshiftPeriod.fromId(cfg.trendshiftPeriod),
            language = cfg.trendshiftLanguage.trim(),
            dateKey = TrendshiftDates.sanitize(
                TrendshiftPeriod.fromId(cfg.trendshiftPeriod), cfg.trendshiftDate),
        )
    }

    /** Persist period + language + date window. Suspending so callers can await the write. */
    suspend fun setFilters(period: TrendshiftPeriod, language: String, dateKey: String = "") {
        sources.setTrendshiftOptions(FeedTab.FEATURED, period.id, language, dateKey)
    }

    private suspend fun resolveBase(): String {
        val cfg = sources.getConfig(FeedTab.FEATURED)
        return cfg.customBaseUrl.trim().ifEmpty { FeedSourceOption.TRENDSHIFT.defaultBaseUrl }
    }

    /** Recommendations list; null when the call fails. */
    suspend fun recommendations(
        period: TrendshiftPeriod,
        language: String,
        dateKey: String = "",
    ): List<TrendshiftRankItem>? {
        api.baseUrl = resolveBase()
        return api.recommendations(period, language.takeIf { it.isNotBlank() }, dateKey)
    }

    suspend fun repository(id: Int): TrendshiftRepoDetail? {
        api.baseUrl = resolveBase()
        return api.repository(id)
    }

    suspend fun languages(): List<String>? {
        api.baseUrl = resolveBase()
        return api.languages()
    }
}
