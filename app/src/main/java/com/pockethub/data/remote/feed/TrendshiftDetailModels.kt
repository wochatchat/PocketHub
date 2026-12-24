package com.pockethub.data.remote.feed

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /repositories/{id}` — the payload behind the Trendshift repo page. */
@Serializable
data class TrendshiftRepoDetail(
    val id: Int = 0,
    val full_name: String = "",
    val description: String? = null,
    val github_url: String = "",
    val trendshift_url: String = "",
    val language: String? = null,
    val license: String? = null,
    val stars: Int = 0,
    val forks: Int = 0,
    val contributors: Int? = null,
    val likes: Int = 0,
    val bookmarks: Int = 0,
    val created_at: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val momentum: TrendshiftMomentum? = null,
    val github_trending_history: List<TrendshiftGhTrending> = emptyList(),
    val achievements: TrendshiftAchievements? = null,
    val social_mentions: TrendshiftMentionsPage? = null,
    val also_like: List<TrendshiftAlsoLike> = emptyList(),
)

@Serializable
data class TrendshiftMomentum(
    val daily_activities: List<TrendshiftActivity> = emptyList(),
    val monthly_activities: List<TrendshiftMonthlyActivity> = emptyList(),
    val trendshift_placements: List<TrendshiftPlacement> = emptyList(),
)

/** One day of activity: stars / forks / merged PRs gained. */
@Serializable
data class TrendshiftActivity(
    val date: String = "",
    val stars: Int = 0,
    val forks: Int = 0,
    val merged_prs: Int = 0,
)

@Serializable
data class TrendshiftMonthlyActivity(
    val year: Int = 0,
    val month: Int = 0,
    val stars: Int = 0,
    val forks: Int = 0,
    val merged_prs: Int = 0,
)

/** A day the repo made Trendshift's own top-25 list. */
@Serializable
data class TrendshiftPlacement(
    val date: String = "",
    val rank: Int = 0,
)

/** A day the repo appeared on GitHub Trending. */
@Serializable
data class TrendshiftGhTrending(
    val trending_language: String? = null,
    val trend_date: String = "",
    val rank: Int = 0,
)

@Serializable
data class TrendshiftAchievements(
    val count: Int = 0,
    val github_trending_first: String? = null,
    val trendshift_lists: Int? = null,
    val trendshift_badges: List<String> = emptyList(),
)

/** `social_mentions` on the detail payload and `GET /repositories/{id}/mentions`. */
@Serializable
data class TrendshiftMentionsPage(
    val data: List<TrendshiftMention> = emptyList(),
    val next_cursor: String? = null,
)

@Serializable
data class TrendshiftMention(
    val platform: String = "",
    val title: String? = null,
    val url: String? = null,
    val score: Int = 0,
)

/**
 * One entry of `also_like`. [stars] and [forks] arrive pre-formatted
 * ("131", "1.1k") or as numbers — [starCount] normalises both, and the UI
 * shows the raw string when it can't be parsed.
 */
@Serializable
data class TrendshiftAlsoLike(
    val repository_id: Int = 0,
    val full_name: String = "",
    val language: String? = null,
    val language_color: String? = null,
    val description: String? = null,
    val stars: String? = null,
    val forks: String? = null,
    val likes: Int = 0,
    val bookmarks: Int = 0,
) {
    /** Raw display string, e.g. "1.1k" — shown verbatim when non-blank. */
    fun displayStars(): String? = stars?.takeIf { it.isNotBlank() }

    /** Parsed integer when the API sent a number or a "1.1k"-style string. */
    fun starCount(): Int? = parseCount(stars)

    companion object {
        fun parseCount(raw: String?): Int? {
            val s = raw?.trim()?.removePrefix("+")?.replace(",", "")?.ifBlank { null } ?: return null
            s.toIntOrNull()?.let { return it }
            val m = Regex("^([0-9]+(?:\\.[0-9]+)?)\\s*([kKmM])$").find(s) ?: return null
            val n = m.groupValues[1].toDouble()
            return when (m.groupValues[2].lowercase()) {
                "k" -> (n * 1_000).toInt()
                "m" -> (n * 1_000_000).toInt()
                else -> null
            }
        }
    }
}

@Serializable
data class TrendshiftLanguages(
    val count: Int = 0,
    val languages: List<String> = emptyList(),
)
