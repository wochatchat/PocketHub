package com.pockethub.ui.trendshift

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.pockethub.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.ui.explore.formatCount
import com.pockethub.ui.components.SectionHeader
import com.pockethub.ui.explore.LangDot

/** Repo name, description, language, license — the page's first block. */
@Composable
internal fun RepoHeader(detail: TrendshiftRepoDetail) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(detail.full_name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        detail.description?.takeIf { it.isNotBlank() }?.let { desc ->
            Spacer(Modifier.height(6.dp))
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val meta = listOfNotNull(detail.language, detail.license).joinToString(" · ")
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** stars / forks / likes / bookmarks in one row. */
@Composable
internal fun RepoStats(detail: TrendshiftRepoDetail) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Stat(Icons.Outlined.Star, formatCount(detail.stars))
        Stat(Icons.Outlined.CallSplit, formatCount(detail.forks))
        if (detail.contributors != null) Stat(Icons.Outlined.Favorite, formatCount(detail.contributors))
        if (detail.likes > 0) Stat(Icons.Outlined.Favorite, formatCount(detail.likes))
        if (detail.bookmarks > 0) Stat(Icons.Outlined.Favorite, formatCount(detail.bookmarks))
    }
}

@Composable
private fun Stat(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "Momentum" — daily stars / forks / merged PRs, plus the period total. */
@Composable
internal fun MomentumSection(detail: TrendshiftRepoDetail, daily: List<com.pockethub.data.remote.feed.TrendshiftActivity>) {
    val totalStars = daily.sumOf { it.stars }
    val totalForks = daily.sumOf { it.forks }
    val totalPrs = daily.sumOf { it.merged_prs }
    SectionBlock(stringResource(R.string.ts_momentum_title)) {
        Text(
            stringResource(R.string.ts_momentum_summary, formatCount(totalStars), formatCount(totalForks), formatCount(totalPrs)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        BarChart(daily.map { it.stars }, modifier = Modifier.fillMaxWidth().height(96.dp))
    }
}

/** The repo's day-by-day rank on Trendshift's own top-25 list. */
@Composable
internal fun PlacementSection(placements: List<com.pockethub.data.remote.feed.TrendshiftPlacement>) {
    SectionBlock(stringResource(R.string.ts_placements_title)) {
        placements.take(10).forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(p.date.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("#${p.rank}", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

/** History of GitHub Trending appearances. */
@Composable
internal fun GhTrendingSection(history: List<com.pockethub.data.remote.feed.TrendshiftGhTrending>) {
    SectionBlock(stringResource(R.string.ts_gh_trending_title)) {
        history.take(10).forEach { h ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(h.trend_date.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(h.trending_language.orEmpty(), style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                Text("#${h.rank}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Achievement badges, as chips. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AchievementsSection(badges: List<String>) {
    SectionBlock(stringResource(R.string.ts_achievements_title)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            badges.forEach { b -> Text(b, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

/** Social mentions (X / Hacker News / Reddit), tappable. */
@Composable
internal fun MentionsSection(mentions: List<com.pockethub.data.remote.feed.TrendshiftMention>) {
    val uriHandler = LocalUriHandler.current
    SectionBlock(stringResource(R.string.ts_mentions_title)) {
        mentions.take(10).forEach { m ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 6.dp).let { mod ->
                    m.url?.takeIf { it.isNotBlank() }?.let { url -> mod.clickable { uriHandler.openUri(url) } } ?: mod
                },
            ) {
                Text(m.platform, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                m.title?.takeIf { it.isNotBlank() }?.let { t ->
                    Text(t, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "You might also like" — each row opens the existing repo detail screen. */
@Composable
internal fun AlsoLikeSection(items: List<com.pockethub.data.remote.feed.TrendshiftAlsoLike>, onNavigateToRepo: (String, String) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        SectionHeader(stringResource(R.string.ts_also_like_title))
        items.forEach { item ->
            val owner = item.full_name.substringBefore('/', "")
            val name = item.full_name.substringAfter('/', "")
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable { onNavigateToRepo(owner, name) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(item.full_name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    item.description?.takeIf { it.isNotBlank() }?.let { d ->
                        Spacer(Modifier.height(2.dp))
                        Text(d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    item.language?.let { lang ->
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LangDot(lang)
                            Spacer(Modifier.width(4.dp))
                            Text(lang, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item.displayStars()?.let { stars ->
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Outlined.Star, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(3.dp))
                    Text(stars, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Shared wrapper: section title + body inside a card. */
@Composable
internal fun SectionBlock(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionHeader(title)
        content()
    }
}

/** Minimal star-gain bar chart drawn with plain Compose — no chart library. */
@Composable
internal fun BarChart(values: List<Int>, modifier: Modifier = Modifier) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        values.forEach { v ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight((v.toFloat() / max).coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)),
            )
        }
    }
}
