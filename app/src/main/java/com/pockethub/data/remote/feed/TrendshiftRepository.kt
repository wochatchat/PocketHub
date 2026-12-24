package com.pockethub.data.remote.feed

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Period + language that shape a Trendshift recommendations request. */
data class TrendshiftFilters(
    val period: TrendshiftPeriod = TrendshiftPeriod.DAILY,
    val language: String = "",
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
        )
    }

    /** Persist period + language. Suspending so callers can await the write. */
    suspend fun setFilters(period: TrendshiftPeriod, language: String) {
        sources.setTrendshiftOptions(FeedTab.FEATURED, period.id, language)
    }

    private suspend fun resolveBase(): String {
        val cfg = sources.getConfig(FeedTab.FEATURED)
        return cfg.customBaseUrl.trim().ifEmpty { FeedSourceOption.TRENDSHIFT.defaultBaseUrl }
    }

    /** Recommendations list; null when the call fails. */
    suspend fun recommendations(period: TrendshiftPeriod, language: String): List<TrendshiftRankItem>? {
        api.baseUrl = resolveBase()
        return api.recommendations(period, language.takeIf { it.isNotBlank() })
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
