package com.pockethub.data.remote.feed

import kotlinx.serialization.Serializable

/**
 * Unified item surfaced by the Explore feed, regardless of which
 * [FeedSourceOption] produced it.
 *
 * The motivation: GitHub Search gives us a fully-populated
 * [com.pockethub.data.model.Repository] (license, topics, timestamps),
 * Trendshift gives us a per-period star gain, and Hacker News /
 * Reddit give us almost no repo stats — only a community post pointing at a
 * GitHub repository. Forcing all of those back into the GitHub [Repository]
 * model loses the community signal and forces us to fake fields we genuinely
 * don't have. This DTO holds the union of "what we can show" so the
 * ExploreScreen card can decide what to render.
 */
@Serializable
data class DiscoverItem(
    /** Stable synthetic id for LazyColumn keys — derived from owner/repo. */
    val id: String,
    val source: FeedSourceOption,
    val owner: String,
    val repo: String,
    /** Canonical repo URL (always github.com/owner/repo regardless of source). */
    val htmlUrl: String,
    val description: String? = null,
    val language: String? = null,
    val stars: Int = 0,
    val forks: Int = 0,
    val topics: List<String> = emptyList(),
    /** Owner's avatar so the card can show the avatar without an extra HTTP call. */
    val ownerAvatarUrl: String? = null,
    /**
     * Momentum metric provided by GitHub Trending API and Trendshift, absent
     * for GitHub Search (which only stores absolute totals). When set, the
     * Explore card labels the item with "↑ X stars this week".
     */
    val starDelta: StarDelta? = null,
    /**
     * The community or package signal that surfaced this repo. Present for
     * Hacker News, Reddit, npm and Lobsters; pure GitHub-backed sources leave
     * this null.
     */
    val communitySignal: CommunitySignal? = null,
    /** Trendshift repository id — set only for Trendshift rows, routes to page A. */
    val trendshiftId: Int? = null,
) {
    val fullName: String get() = "$owner/$repo"

    companion object {
        /** Stable id derived from owner/repo — used for LazyColumn `key =`. */
        fun stableId(owner: String, repo: String): String = "$owner/$repo"
    }
}

/**
 * Time-windowed star growth. The Explore card prints this as
 * "↑ N stars in the past day/week/month" when [StarDelta.allDelta] is non-zero.
 */
@Serializable
data class StarDelta(
    /** Net new stars over the window. */
    val delta: Int,
    /** Period label, e.g. "day", "week", "month" — only used for UI copy. */
    val periodLabel: String,
)

/**
 * A community or package signal that surfaced this repository.
 * Lets the Explore card print a credits line such as
 * "On Hacker News · 412 points", "On npm · 1.4M downloads" or
 * "On Lobsters · 40 points".
 */
@Serializable
data class CommunitySignal(
    val platform: Platform,
    val postTitle: String? = null,
    /** Permalink to the originating post (HN thread URL or Reddit permalink). */
    val postUrl: String,
    val score: Int = 0,
    val author: String? = null,
    val subreddit: String? = null,
) {
    @Serializable
    enum class Platform { HACKER_NEWS, REDDIT, NPM, LOBSTERS }
}
