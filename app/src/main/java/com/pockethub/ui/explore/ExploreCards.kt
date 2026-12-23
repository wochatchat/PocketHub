package com.pockethub.ui.explore

import com.pockethub.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.data.model.FeedEvent
import com.pockethub.data.remote.feed.CommunitySignal
import com.pockethub.data.remote.feed.DiscoverItem
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex
import androidx.compose.foundation.layout.widthIn
import com.pockethub.ui.components.PhAsyncImage

@Composable
internal fun FeedEventCard(
    ev: FeedEvent,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val repoName = ev.repo?.name
    val ownerLogin = repoName?.substringBefore('/', "")?.ifEmpty { null }
    val repoShort = repoName?.substringAfter('/', "")?.ifEmpty { null } ?: repoName

    val (verb, secondary) = describeFeedEvent(ev)

    val base = modifier.fillMaxWidth().padding(horizontal = 16.dp)
    val mod = if (ownerLogin != null && repoShort != null) {
        base.clickable { onNavigateToRepo(ownerLogin, repoShort) }
    } else base

    com.pockethub.ui.components.EnhancedCard(
        modifier = mod,
        onClick = if (ownerLogin != null && repoShort != null) {
            { onNavigateToRepo(ownerLogin, repoShort) }
        } else null,
        elevation = 2.dp,
        gradientIntensity = 0.05f,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ev.actor?.avatarUrl?.let { url ->
                    PhAsyncImage(
                        model = url,
                        contentDescription = ev.actor.login,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable {
                                ev.actor?.login?.let { login -> onNavigateToUser(login) }
                            },
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = ev.actor?.displayLogin ?: ev.actor?.login ?: stringResource(R.string.feed_someone),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clickable {
                        ev.actor?.login?.let { login -> onNavigateToUser(login) }
                    },
                )
                Text(" $verb", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (repoShort != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DeveloperMode, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(repoName ?: "", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (secondary.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(secondary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            ev.createdAt?.let { ts ->
                Spacer(Modifier.height(6.dp))
                Text(formatTimeAgo(LocalContext.current.resources, ts), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Compact pinned-repo card for the horizontal scroller at the top of Explore.
 * Sized so ~2.2 cards fit the content width (the 0.2 peeks from the edge to
 * signal scrollability) while matching the lists' 16dp horizontal padding.
 * Name-only — no icon, no owner line.
 */
@Composable
internal fun PinnedRepoCard(
    slug: String,
    onClick: () -> Unit,
) {
    val repo = slug.substringAfter('/', slug)
    val owner = slug.substringBefore('/', "")
    // Two-plus cards per screen width: avatar + repo name over the owner
    // handle. Sized against the lists' 32dp padding + one 8dp gap.
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val cardWidth = ((screenW - 40) / 2.2f).dp
    Row(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(
                0.5.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhAsyncImage(
            model = "https://github.com/$owner.png?size=80",
            contentDescription = null,
            modifier = Modifier.size(34.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                repo,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                owner,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun describeFeedEvent(ev: FeedEvent): Pair<String, String> {
    return when (ev.type) {
        "PushEvent" -> {
            val count = ev.payload?.size ?: ev.payload?.commits?.size ?: 0
            val cMsgs = ev.payload?.commits?.mapNotNull { it.message }
                ?.take(3)?.joinToString("\n") { "· " + it.substringBefore("\n").take(80) }
                .orEmpty()
            stringResource(R.string.feed_push_verb, count) to cMsgs
        }
        "WatchEvent" -> stringResource(R.string.feed_starred_verb) to ""
        "ForkEvent" -> {
            val f = ev.payload?.forkee?.fullName
            stringResource(R.string.feed_forked_verb) to (f?.let { stringResource(R.string.feed_forked_as, it) } ?: "")
        }
        "CreateEvent" -> {
            when (ev.payload?.refType) {
                "repository" -> stringResource(R.string.feed_created_repository)
                "branch" -> stringResource(R.string.feed_created_branch, ev.payload?.ref ?: "")
                "tag"    -> stringResource(R.string.feed_created_tag, ev.payload?.ref ?: "")
                else     -> stringResource(R.string.feed_created_default, ev.payload?.refType ?: "ref")
            } to ""
        }
        "DeleteEvent" -> {
            when (ev.payload?.refType) {
                "repository" -> stringResource(R.string.feed_deleted_repository)
                "branch" -> stringResource(R.string.feed_deleted_branch, ev.payload?.ref ?: "")
                "tag"    -> stringResource(R.string.feed_deleted_tag, ev.payload?.ref ?: "")
                else     -> stringResource(R.string.feed_deleted_default, ev.payload?.refType ?: "ref")
            } to ""
        }
        "PublicEvent" -> stringResource(R.string.feed_public) to ""
        "ReleaseEvent" -> stringResource(R.string.feed_released) to ""
        else -> {
            val pretty = ev.type.removeSuffix("Event")
                .replace("(?=[A-Z])".toRegex(), " ")
                .trim().lowercase()
                .replaceFirstChar { it.uppercase() }
            stringResource(R.string.feed_unknown, pretty) to ""
        }
    }
}

internal fun formatTimeAgo(resources: android.content.res.Resources, iso: String): String {
    return try {
        val v = iso.trim().replace("Z", "+00:00")
        val ts = java.time.OffsetDateTime.parse(v).toInstant().toEpochMilli()
        val diff = (System.currentTimeMillis() - ts).coerceAtLeast(0)
        val mins = diff / 60_000
        when {
            mins < 1L    -> resources.getString(R.string.time_ago_just_now)
            mins < 60L   -> resources.getString(R.string.time_ago_minutes, mins)
            mins < 1440L -> resources.getString(R.string.time_ago_hours, mins / 60)
            else         -> resources.getString(R.string.time_ago_days, mins / 1440)
        }
    } catch (_: Exception) { iso.take(10) }
}


@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun DiscoverItemCard(
    item: DiscoverItem,
    onClick: () -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    rank: Int = 0,
) {
    val stops = com.pockethub.ui.components.spectrumStops()
    val dark = com.pockethub.ui.theme.LocalDarkTheme.current
    val langColor = parseColorHex(languageColorHex(item.language))
        ?: MaterialTheme.colorScheme.primary
    com.pockethub.ui.components.PhCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp),
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            // Coloured spine — the language hue glows down the left edge.
            Box(
                Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            listOf(langColor, langColor.copy(alpha = 0.35f))
                        )
                    ),
            )
            Row(Modifier.weight(1f).padding(start = 12.dp, end = 14.dp, top = 14.dp, bottom = 14.dp)) {
                // Rank badge — gradient coin for the top three, quiet text after.
                if (rank > 0) {
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (rank <= 3) Brush.linearGradient(
                                    listOf(stops[(rank - 1) % stops.size], stops[rank % stops.size])
                                ) else Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = rank.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                            color = if (rank <= 3) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    // Name line — the repo IS the headline: large, loud, single line.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val avatar = item.ownerAvatarUrl
                        if (!avatar.isNullOrBlank()) {
                            PhAsyncImage(
                                model = avatar,
                                contentDescription = item.owner,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, langColor.copy(alpha = 0.5f), CircleShape)
                                    .clickable { onNavigateToUser(item.owner) },
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = item.owner,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = " / ",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline,
                        )
                        Text(
                            text = item.repo,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (!item.description.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 18.sp,
                        )
                    }

                    // Momentum badge — filled gradient pill, the card's one saturated accent.
                    if (item.starDelta != null) {
                        Spacer(Modifier.height(10.dp))
                        Row {
                            Surface(
                                shape = CircleShape,
                                color = Color.Transparent,
                            ) {
                                Row(
                                    Modifier
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    langColor.copy(alpha = 0.9f),
                                                    langColor.copy(alpha = 0.55f),
                                                )
                                            ),
                                            CircleShape,
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.TrendingUp,
                                        null,
                                        modifier = Modifier.size(13.dp),
                                        tint = Color.White,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.feed_item_star_delta,
                                            formatCount(item.starDelta.delta),
                                            item.starDelta.periodLabel,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    item.communitySignal?.let { sig ->
                        Spacer(Modifier.height(8.dp))
                        CommunitySignalRow(sig)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.language != null) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(langColor)
                                    .shadow(6.dp, CircleShape, clip = false, ambientColor = langColor, spotColor = langColor),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                item.language,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        if (item.stars > 0) {
                            StatPill(icon = Icons.Outlined.Star, text = formatCount(item.stars), tint = stops[0])
                            Spacer(Modifier.width(8.dp))
                        }
                        if (item.forks > 0) {
                            StatPill(icon = Icons.Outlined.CallSplit, text = formatCount(item.forks), tint = stops[1])
                        }
                    }
                    if (item.topics.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            item.topics.take(4).forEach { topic ->
                                Text(
                                    "#$topic",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            if (item.topics.size > 4) {
                                Text(
                                    "+${item.topics.size - 4}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, modifier = Modifier.size(12.dp), tint = tint)
        Spacer(Modifier.width(3.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun CommunitySignalRow(sig: CommunitySignal) {
    val platformLabel = when (sig.platform) {
        CommunitySignal.Platform.HACKER_NEWS -> stringResource(R.string.feed_signal_hn)
        CommunitySignal.Platform.REDDIT -> stringResource(R.string.feed_signal_reddit, sig.subreddit.orEmpty())
        CommunitySignal.Platform.NPM -> stringResource(R.string.feed_signal_npm)
        CommunitySignal.Platform.LOBSTERS -> stringResource(R.string.feed_signal_lobsters)
    }
    val line = buildString {
        append(platformLabel)
        if (sig.platform == CommunitySignal.Platform.NPM && sig.score > 0) {
            append("  ·  ").append(stringResource(R.string.feed_signal_downloads, formatCount(sig.score)))
        } else if (sig.score > 0) {
            append("  ·  ").append(stringResource(R.string.feed_signal_score, formatCount(sig.score)))
        }
        if (!sig.author.isNullOrBlank()) append("  ·  ").append(stringResource(R.string.feed_signal_by, sig.author))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Public, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(
            text = line,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Tiny colored dot used as the language indicator. Looks up a known color table. */
@Composable
internal fun LangDot(language: String) {
    val color = parseColorHex(languageColorHex(language)) ?: MaterialTheme.colorScheme.outline
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
}

internal fun formatCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fk".format(n / 1_000.0)
    else -> n.toString()
}

/**
 * Compact card for a pinned repo entry. The slug is "owner/repo"; we split it for
 * visual hierarchy and route to the repo detail screen on tap.
 */
