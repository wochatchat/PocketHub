package com.pockethub.ui.curated

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.pockethub.R

/**
 * Compact relative-time helpers shared by the curated screens (feed cards,
 * notifications, history, profile work list, repo overview).
 */

/** "just now" / "5m" / "3h" / "2d" for compact feed meta rows. */
@Composable
internal fun curatedAgo(iso: String?): String {
    val parsed = iso?.let { curatedParseIsoInstant(it) } ?: return ""
    return curatedAgoSince(parsed)
}

/** Same labels as [curatedAgo] for an epoch-millisecond timestamp (history entries). */
@Composable
internal fun curatedAgoEpoch(epochMs: Long): String = curatedAgoSince(epochMs)

@Composable
private fun curatedAgoSince(parsed: Long): String {
    val minutes = ((System.currentTimeMillis() - parsed) / 60_000L).coerceAtLeast(0L)
    val res = LocalContext.current.resources
    return when {
        minutes < 1 -> res.getString(R.string.curated_ago_now)
        minutes < 60 -> res.getString(R.string.curated_ago_minutes, minutes)
        minutes < 60 * 24 -> res.getString(R.string.curated_ago_hours, minutes / 60)
        else -> res.getString(R.string.curated_ago_days, minutes / (60 * 24))
    }
}

internal fun curatedParseIsoInstant(iso: String): Long? {
    return try {
        // minSdk is 26, so java.time is available without desugaring.
        java.time.Instant.parse(iso).toEpochMilli()
    } catch (_: Exception) {
        null
    }
}
