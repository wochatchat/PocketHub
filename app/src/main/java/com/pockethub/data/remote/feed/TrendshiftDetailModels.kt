package com.pockethub.data.remote.feed

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads a field that the API may send as a JSON number or as a formatted
 * string ("2,390") into an Int. A wrong wire type must not fail the whole
 * payload — unknown / junk text decodes as null.
 */
internal object LenientIntSerializer : KSerializer<Int?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int? {
        val raw = (decoder as? JsonDecoder)?.decodeJsonElement() as? JsonPrimitive
            ?: return decoder.decodeNullableInlineInt()
        if (raw.isString) {
            return raw.content.replace(Regex("[^0-9-]"), "").toIntOrNull()
        }
        return raw.content.toIntOrNull()
    }

    private fun Decoder.decodeNullableInlineInt(): Int? =
        runCatching { decodeInt() }.getOrNull()

    override fun serialize(encoder: Encoder, value: Int?) {
        if (value == null) encoder.encodeNull() else encoder.encodeInt(value)
    }
}

/** String field that may arrive as a JSON number or a quoted string. */
object LenientStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val raw = (decoder as? JsonDecoder)?.decodeJsonElement() as? JsonPrimitive
            ?: return runCatching { decoder.decodeString() }.getOrDefault("")
        return raw.content
    }

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
}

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
    /** Null for most repos; a number in practice, but the API doc says string — accept both. */
    @Serializable(with = LenientIntSerializer::class) val contributors: Int? = null,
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

/** A day the repo made Trendshift's own top-25 list.
 *  [language] is "" for the overall list and a language name for the
 *  per-language list — the site renders those as two separate strips. */
@Serializable
data class TrendshiftPlacement(
    val date: String = "",
    val rank: Int = 0,
    val language: String = "",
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
    val github_trending_first: TrendshiftGhFirst? = null,
    /** "daily", "daily, weekly and monthly", … — free text, not a count. */
    val trendshift_lists: String? = null,
    val trendshift_badges: List<TrendshiftBadge> = emptyList(),
)

/** `achievements.github_trending_first`. */
@Serializable
data class TrendshiftGhFirst(
    val rank: Int = 0,
    val date: String? = null,
)

/** One medal in `achievements.trendshift_badges`.
 *  e.g. `{timeframe:"daily", language:"Dart", label:"#1 Dart Repository Of The Day"}` —
 *  [language] is null for the overall list. */
@Serializable
data class TrendshiftBadge(
    val timeframe: String = "",
    val language: String? = null,
    val label: String = "",
)

/** `social_mentions` on the detail payload and `GET /repositories/{id}/mentions`. */
@Serializable
data class TrendshiftMentionsPage(
    val data: List<TrendshiftMention> = emptyList(),
    val next_cursor: String? = null,
)

@Serializable
data class TrendshiftMention(
    // The public API sends `id` as a JSON number; the doc says string.
    // Accept both — a strict String decoder would throw on numeric ids.
    @Serializable(with = LenientStringSerializer::class) val id: String = "",
    val platform: String = "",
    val title: String? = null,
    /** The site sends `link`; some payloads (older contract) use `url`. */
    val link: String? = null,
    val url: String? = null,
    val author_handle: String? = null,
    val posted_at: String? = null,
    val content: String? = null,
) {
    /** Tappable destination, whichever field the payload used. */
    fun targetUrl(): String? = link?.takeIf { it.isNotBlank() } ?: url?.takeIf { it.isNotBlank() }
}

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
