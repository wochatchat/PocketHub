package com.pockethub.ui.trendshift

import androidx.compose.foundation.background
import com.pockethub.data.remote.feed.TrendshiftMomentum
import com.pockethub.data.remote.feed.TrendshiftDates
import com.pockethub.data.remote.feed.TrendshiftAchievements
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.remote.feed.TrendshiftAlsoLike
import com.pockethub.data.remote.feed.TrendshiftBadge
import com.pockethub.data.remote.feed.TrendshiftMention
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.ui.components.PhCard
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex
import com.pockethub.ui.explore.formatCount

/**
 * Top block, in the site's order: a tappable card holding only this
 * repository's own info (name → description → stat strip) that opens the
 * GitHub repo page, then the action row (Visit GitHub · Like · Bookmark).
 */
@Composable
internal fun RepoHeader(
    detail: TrendshiftRepoDetail,
    onOpenUrl: (String) -> Unit,
    onOpenRepo: () -> Unit = {},
) {
    // Only the current project's own info sits inside the tappable card; the
    // action row (Visit GitHub · Like · Bookmark) stays outside it so that a
    // tap on those buttons never also triggers the jump to the repo page.
    Column(Modifier.fillMaxWidth()) {
        PhCard(Modifier.fillMaxWidth(), onClick = onOpenRepo) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        detail.full_name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.ts_open_repo),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                detail.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                RepoStats(detail)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            detail.github_url.takeIf { it.isNotBlank() }?.let { url ->
                AssistAction(
                    text = stringResource(R.string.ts_visit_github),
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    onClick = { onOpenUrl(url) },
                )
            }
            if (detail.likes > 0) CountStat(Icons.Outlined.FavoriteBorder, detail.likes, R.string.ts_likes)
            if (detail.bookmarks > 0) CountStat(Icons.Outlined.BookmarkBorder, detail.bookmarks, R.string.ts_bookmarks)
        }
    }
}

/** The rounded "Visit GitHub" button on the site's action row. */
@Composable
private fun AssistAction(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CountStat(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int, label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(label, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** site: "Dart · 72.1k ★ · 2.8k ⑂ · 1 contributors · GNU AGPL v3.0" one line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepoStats(detail: TrendshiftRepoDetail) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        detail.language?.takeIf { it.isNotBlank() }?.let { lang ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LanguageDot(lang)
                Spacer(Modifier.width(5.dp))
                Text(lang, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        StatUnit(Icons.Outlined.Star, formatCount(detail.stars))
        StatUnit(Icons.AutoMirrored.Outlined.CallSplit, formatCount(detail.forks))
        detail.contributors?.let { n ->
            Text(
                stringResource(R.string.ts_contributors, n),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        detail.license?.takeIf { it.isNotBlank() }?.let { lic ->
            Text(lic, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatUnit(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LanguageDot(lang: String) {
    val color = parseColorHex(languageColorHex(lang)) ?: MaterialTheme.colorScheme.outline
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

/**
 * Achievements, matching the site's secondary card: title row + a wrap of
 * medal chips, each labelled like "#1 Repository Of The Day".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AchievementsCard(achievements: TrendshiftAchievements) {
    if (achievements.trendshift_badges.isEmpty() && achievements.github_trending_first == null) return
    PhCard(Modifier.fillMaxWidth(), onClick = null) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                stringResource(R.string.ts_achievements_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                achievements.trendshift_badges.forEach { badge -> BadgeChip(badge) }
                achievements.github_trending_first?.let { first ->
                    val date = first.date.orEmpty()
                    val label = if (first.rank > 1) {
                        stringResource(R.string.ts_badge_github_rank, first.rank, date)
                    } else {
                        stringResource(R.string.ts_badge_github_first, date)
                    }
                    BadgeChip(TrendshiftBadge(timeframe = "github", label = label))
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(badge: TrendshiftBadge) {
    val tint = when (badge.timeframe.lowercase()) {
        "daily" -> MaterialTheme.colorScheme.primary
        "weekly" -> MaterialTheme.colorScheme.tertiary
        "monthly" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.10f),
    ) {
        Text(
            badge.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

/**
 * Momentum → "Activity and trending": a card with a date range and a
 * Daily/Monthly toggle, three metric totals with a bar chart, and the
 * Trendshift Trending rank strips (overall + per language).
 */
@Composable
internal fun MomentumCard(momentum: TrendshiftMomentum, language: String?) {
    var monthly by remember { mutableStateOf(false) }
    if (momentum.daily_activities.isEmpty() && momentum.monthly_activities.isEmpty()) return

    PhCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                stringResource(R.string.ts_activity_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.ts_activity_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rangeLabel(momentum, monthly),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                PeriodToggle(monthly = monthly, onPick = { monthly = it })
            }
            Spacer(Modifier.height(12.dp))

            if (monthly) {
                MetricChart(
                    label = stringResource(R.string.ts_metric_stars),
                    values = momentum.monthly_activities.map { it.stars },
                    days = momentum.monthly_activities.size,
                    unit = stringResource(R.string.ts_unit_months),
                )
                MetricChart(
                    label = stringResource(R.string.ts_metric_forks),
                    values = momentum.monthly_activities.map { it.forks },
                    days = momentum.monthly_activities.size,
                    unit = stringResource(R.string.ts_unit_months),
                )
                MetricChart(
                    label = stringResource(R.string.ts_metric_prs),
                    values = momentum.monthly_activities.map { it.merged_prs },
                    days = momentum.monthly_activities.size,
                    unit = stringResource(R.string.ts_unit_months),
                )
            } else {
                MetricChart(
                    label = stringResource(R.string.ts_metric_stars),
                    values = momentum.daily_activities.map { it.stars },
                    days = momentum.daily_activities.size,
                    unit = stringResource(R.string.ts_unit_days),
                )
                MetricChart(
                    label = stringResource(R.string.ts_metric_forks),
                    values = momentum.daily_activities.map { it.forks },
                    days = momentum.daily_activities.size,
                    unit = stringResource(R.string.ts_unit_days),
                )
                MetricChart(
                    label = stringResource(R.string.ts_metric_prs),
                    values = momentum.daily_activities.map { it.merged_prs },
                    days = momentum.daily_activities.size,
                    unit = stringResource(R.string.ts_unit_days),
                )
            }

            RankStrips(momentum, language)
        }
    }
}

/** "Oct 25 – Dec 24, 2026" — the range the chart covers, same as the site. */
@Composable
private fun rangeLabel(momentum: TrendshiftMomentum, monthly: Boolean): String {
    val dates = if (monthly) {
        momentum.monthly_activities.map { "%04d-%02d-01".format(it.year, it.month) }
    } else {
        momentum.daily_activities.map { TrendshiftDates.isoDay(it.date) }
    }.filter { it.isNotBlank() }
    if (dates.isEmpty()) return ""
    val first = TrendshiftDates.shortLabel(dates.first(), dates.last().take(4).toIntOrNull() ?: 0)
    val last = TrendshiftDates.shortLabel(dates.last(), dates.last().take(4).toIntOrNull() ?: 0)
    return "$first – $last"
}

/** Daily · Monthly segmented switch (site: radiogroup with a pill slider). */
@Composable
private fun PeriodToggle(monthly: Boolean, onPick: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf(false to stringResource(R.string.ts_toggle_daily), true to stringResource(R.string.ts_toggle_monthly))
            .forEach { (value, label) ->
                val selected = value == monthly
                Box(
                    Modifier
                        .background(
                            if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            RoundedCornerShape(6.dp),
                        )
                        .clickable { onPick(value) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
    }
}

/**
 * One metric with its total ("Stars +72,561 in 61 days") and a line+area
 * sparkline, mirroring the site's chart blocks. The peak value is labelled
 * at the top-right, as on the site.
 */
@Composable
private fun MetricChart(label: String, values: List<Int>, days: Int, unit: String) {
    if (values.isEmpty()) return
    val total = values.sum()
    val peak = values.maxOrNull() ?: 0
    val line = MaterialTheme.colorScheme.primary
    val fill = line.copy(alpha = 0.15f)
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text(
                "+" + formatCount(total),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.ts_in_days, days, unit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (peak > 0) {
                Text(
                    formatCount(peak),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            val maxV = peak.coerceAtLeast(1).toFloat()
            val w = size.width
            val h = size.height
            // baseline + mid grid
            drawLine(grid, Offset(0f, h), Offset(w, h), strokeWidth = 1f)
            drawLine(grid, Offset(0f, h / 2), Offset(w, h / 2), strokeWidth = 1f)
            if (values.size < 2) return@Canvas
            val step = w / (values.size - 1)
            val pts = values.mapIndexed { i, v -> Offset(i * step, h - (v / maxV) * h) }
            val path = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val area = Path().apply {
                addPath(path)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(area, fill)
            drawPath(path, line, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * "Trendshift Trending — where the repository ranked each day it made the
 * top 25": one strip per ranking scope (overall, then each language the repo
 * was ranked in). Each cell is a day; ranked days show the rank number,
 * rank #1 is accented, days off the list stay as a muted resting cell.
 */
@Composable
private fun RankStrips(momentum: TrendshiftMomentum, language: String?) {
    val placements = momentum.trendshift_placements.filter { it.rank > 0 }
    if (placements.isEmpty()) return
    val days = momentum.daily_activities.map { TrendshiftDates.isoDay(it.date) }
        .filter { it.isNotBlank() }
    if (days.isEmpty()) return

    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            stringResource(R.string.ts_rank_strips_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.ts_rank_strips_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(6.dp))

    val scopes = listOf("" to stringResource(R.string.ts_rank_overall)) +
        placements.map { it.language.trim() }.filter { it.isNotBlank() }.distinct()
            .map { it to stringResource(R.string.ts_rank_in_language, it) }

    scopes.forEach { (scope, title) ->
        val byDay = placements.filter { it.language.trim() == scope }
            .associate { TrendshiftDates.isoDay(it.date) to it.rank }
        if (byDay.isEmpty()) return@forEach
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            RankStrip(days = days, ranks = byDay)
        }
    }
}

/** A row of day cells; the cell width shrinks so a 60+ day window still fits. */
@Composable
private fun RankStrip(days: List<String>, ranks: Map<String, Int>) {
    val gap = 2.dp
    Row(
        modifier = Modifier.fillMaxWidth().height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        days.forEach { day ->
            val rank = ranks[day]
            val bg = when {
                rank == null -> MaterialTheme.colorScheme.surfaceContainerHighest
                rank == 1 -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.secondaryContainer
            }
            val fg = when {
                rank == null -> Color.Transparent
                rank == 1 -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSecondaryContainer
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(bg),
                contentAlignment = Alignment.Center,
            ) {
                if (rank != null) {
                    Text(
                        rank.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Social mentions — a date-grouped timeline like the site: "Dec 19 / 1 post"
 * on the left, then mention cards linked out ("Read full on X"). One day
 * group per call so the list can place each group in its own lazy item.
 */
@Composable
internal fun MentionGroup(day: String, list: List<TrendshiftMention>, onOpenUrl: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column(Modifier.width(72.dp)) {
            Text(
                dayShort(day),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.ts_mentions_posts, list.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            list.forEach { MentionRow(it, onOpenUrl) }
        }
    }
}

@Composable
private fun dayShort(day: String): String =
    TrendshiftDates.shortLabel(day, day.take(4).toIntOrNull() ?: 0)

@Composable
private fun MentionRow(m: TrendshiftMention, onOpenUrl: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        m.content?.takeIf { it.isNotBlank() }?.let { text ->
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
        }
        m.targetUrl()?.let { url ->
            Row(
                Modifier.clickable { onOpenUrl(url) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.ts_read_full_on, m.platform.uppercase()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                m.author_handle?.takeIf { it.isNotBlank() }?.let { handle ->
                    Text(
                        " · @$handle",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * "You might also like" — repositories close to this one. Tapping opens that
 * repo's GitHub detail page ([onOpen] receives owner and repo name). Emits
 * one lazy item per related repo (see [MentionGroup] for why).
 */
internal fun androidx.compose.foundation.lazy.LazyListScope.AlsoLikeSection(
    items: List<TrendshiftAlsoLike>,
    onOpen: (String, String) -> Unit,
) {
    items.forEachIndexed { index, item ->
        item(key = "also_${item.repository_id}_$index", contentType = "also") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AlsoLikeCard(item, onOpen)
            }
        }
    }
}

@Composable
private fun AlsoLikeCard(item: TrendshiftAlsoLike, onOpen: (String, String) -> Unit) {
    PhCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        onClick = {
            item.full_name.split("/").takeIf { it.size == 2 }?.let { (o, r) -> onOpen(o, r) }
        },
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                item.full_name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.description?.takeIf { it.isNotBlank() }?.let { d ->
                Spacer(Modifier.height(2.dp))
                Text(
                    d,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item.language?.takeIf { it.isNotBlank() }?.let { lang ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val c = parseColorHex(item.language_color) ?: parseColorHex(languageColorHex(lang))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c ?: MaterialTheme.colorScheme.outline))
                        Spacer(Modifier.width(4.dp))
                        Text(lang, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item.displayStars()?.let { stars ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.StarBorder, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(3.dp))
                        Text(stars, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Section title + optional subtitle, used for the page's list blocks. */
@Composable
internal fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        subtitle?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(2.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
