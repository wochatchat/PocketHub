package com.pockethub.data.remote.feed

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Rank period of the Trendshift recommendations list.
 *
 * [path] is the API path segment; [id] is persisted in
 * [FeedSourceConfig.trendshiftPeriod] so the choice survives restarts.
 */
@Serializable
enum class TrendshiftPeriod(val id: String, val path: String) {
    DAILY("daily", "daily"),
    WEEKLY("weekly", "weekly"),
    MONTHLY("monthly", "monthly"),
    YEARLY("yearly", "yearly");

    companion object {
        fun fromId(value: String?): TrendshiftPeriod =
            entries.firstOrNull { it.id == value } ?: DAILY
    }
}

/** One row of `GET /recommendations/{period}`. */
@Serializable
data class TrendshiftRankItem(
    val rank: Int = 0,
    val score: Int = 0,
    val full_name: String = "",
    val language: String? = null,
    val repository_id: Int = 0,
    val repository_description: String? = null,
    val repository_stars: Int = 0,
    val repository_forks: Int = 0,
    @SerialName("repository_stars_gained") val repositoryStarsGained: Int = 0,
    @SerialName("repository_forks_gained") val repositoryForksGained: Int = 0,
    val like_count: Int = 0,
    val bookmark_count: Int = 0,
) {
    val owner: String get() = full_name.substringBefore('/', "")
    val repository: String get() = full_name.substringAfter('/', full_name)
}
