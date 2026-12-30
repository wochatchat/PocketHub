package com.pockethub.ui.curated

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.feed.TrendshiftAlsoLike
import com.pockethub.data.remote.feed.TrendshiftDates
import com.pockethub.data.remote.feed.TrendshiftMention
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex
import com.pockethub.ui.explore.formatCount
import com.pockethub.ui.trendshift.AchievementsCard
import com.pockethub.ui.trendshift.MomentumCard
import com.pockethub.ui.trendshift.TrendshiftRepoViewModel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.blobAt

/** Jewel tile tones — kept in step with JewelExplore's gems. */
private val TsJewelTeal = Color(0xFF0F4A47)
private val TsJewelViolet = Color(0xFF6B4FA3)
private val TsJewelPlum = Color(0xFF7A3858)
private val TsJewelNavy = Color(0xFF0B294A)
private val TsJewelTones = listOf(TsJewelTeal, TsJewelViolet, TsJewelPlum, TsJewelNavy)

private val TsInkBlue = Color(0xFF2563EB)
private val TsInkForkAmber = Color(0xFFD97706)

/**
 * Curated Trendshift repository page (Ink & Stone dossier / Jewel Serif
 * Night exhibit). The masthead, section ribbons and mention / related rows
 * are re-drawn; the data-heavy momentum charts and achievement chips stay
 * the legacy composables so every number pipeline is unchanged.
 */
@Composable
fun CuratedTrendshiftScreen(
    look: StyleLook,
    onBack: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    vm: TrendshiftRepoViewModel,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val detail = state.detail
    val pal = look.palette
    val openUrl: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) } }
    val openRepo: () -> Unit = {
        detail?.full_name?.split("/")?.takeIf { it.size == 2 }?.let { (o, r) -> onNavigateToRepo(o, r) }
    }

    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        when {
            state.loading && detail == null -> CircularProgressIndicator(
                color = pal.ink,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(28.dp),
            )
            detail == null -> Column(
                Modifier.fillMaxSize().padding(horizontal = look.metrics.margin).statusBarsPadding(),
            ) {
                Spacer(Modifier.height(8.dp))
                CuratedTsCircle(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) { onBack() }
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.loading_failed),
                    style = TextStyle(
                        fontFamily = if (look.spec == StyleSpec.JewelSerifNight) PlayfairFamily else LexendFamily,
                        fontWeight = FontWeight.SemiBold, fontSize = 24.sp, color = pal.ink,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    state.error ?: "",
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
                )
                Spacer(Modifier.height(16.dp))
                CuratedTsPill(look, label = stringResource(R.string.action_retry), filled = true, onClick = { vm.load() })
                Spacer(Modifier.weight(1.4f))
            }
            else -> CuratedTrendshiftBody(
                look = look,
                detail = detail,
                onBack = onBack,
                onOpenUrl = openUrl,
                onOpenRepo = openRepo,
                onNavigateToRepo = onNavigateToRepo,
            )
        }
    }
}

@Composable
private fun CuratedTrendshiftBody(
    look: StyleLook,
    detail: TrendshiftRepoDetail,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenRepo: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val margin = look.metrics.margin
    val view = LocalView.current
    val githubUrl = detail.github_url.takeIf { it.isNotBlank() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(if (jewel) 12.dp else 0.dp),
    ) {
        item(key = "ts_topbar") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CuratedTsCircle(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) {
                    Haptics.tick(view); onBack()
                }
                Spacer(Modifier.width(12.dp))
                Eyebrow(if (jewel) "pockethub · trendshift" else "pockethub · dossier", pal.secondary)
                Spacer(Modifier.weight(1f))
                if (githubUrl != null) {
                    CuratedTsCircle(look, Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.ts_visit_github), filled = jewel) {
                        Haptics.tick(view); onOpenUrl(githubUrl)
                    }
                }
            }
        }

        item(key = "ts_head") {
            when (look.spec) {
                StyleSpec.InkStone -> InkTsHead(look, detail, onOpenRepo, onOpenUrl)
                StyleSpec.JewelSerifNight -> JewelTsHead(look, detail, onOpenRepo, onOpenUrl)
            }
        }

        val momentum = detail.momentum
        if (momentum != null && (momentum.daily_activities.isNotEmpty() || momentum.monthly_activities.isNotEmpty())) {
            item(key = "ts_momentum") {
                TsSection(margin) {
                    TsSectionHead(look, stringResource(R.string.ts_momentum_title), stringResource(R.string.ts_momentum_subtitle))
                    Spacer(Modifier.height(10.dp))
                    CuratedTsLegacyPlate(look) { MomentumCard(momentum, detail.language) }
                }
            }
        }

        detail.achievements?.let { a ->
            if (a.trendshift_badges.isNotEmpty() || a.github_trending_first != null) {
                item(key = "ts_achievements") {
                    TsSection(margin) {
                        CuratedTsLegacyPlate(look) { AchievementsCard(a) }
                    }
                }
            }
        }

        val mentions = detail.social_mentions?.data.orEmpty()
        if (mentions.isNotEmpty()) {
            item(key = "ts_mentions_title") {
                TsSection(margin) {
                    TsSectionHead(look, stringResource(R.string.ts_mentions_title), stringResource(R.string.ts_mentions_subtitle))
                }
            }
            val groups = mentions
                .sortedByDescending { it.posted_at.orEmpty() }
                .groupBy { TrendshiftDates.isoDay(it.posted_at) }
            groups.forEach { (day, list) ->
                item(key = "ts_mention_$day", contentType = "mention") {
                    TsSection(margin) {
                        CuratedTsMentionGroup(look, day, list, onOpenUrl)
                    }
                }
            }
        }

        if (detail.also_like.isNotEmpty()) {
            item(key = "ts_also_title") {
                TsSection(margin) {
                    TsSectionHead(
                        look,
                        stringResource(R.string.ts_also_like_title),
                        stringResource(R.string.ts_also_like_subtitle, detail.full_name),
                    )
                }
            }
            items(detail.also_like.size, key = { "ts_also_${detail.also_like[it].repository_id}_$it" }) { idx ->
                val item = detail.also_like[idx]
                Box(Modifier.padding(horizontal = margin).padding(top = if (jewel) 6.dp else 4.dp)) {
                    when (look.spec) {
                        StyleSpec.InkStone -> InkTsAlsoRow(look, item) { openAlso(item, onNavigateToRepo) }
                        StyleSpec.JewelSerifNight -> JewelTsAlsoTile(look, item, idx) { openAlso(item, onNavigateToRepo) }
                    }
                }
            }
        }

        item(key = "ts_footer") {
            Column(
                Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (jewel) "— end of the exhibit —" else "— end of the dossier —",
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontSize = 13.sp,
                        color = pal.tertiary,
                    ),
                )
            }
        }
    }
}

private fun openAlso(item: TrendshiftAlsoLike, onNavigateToRepo: (String, String) -> Unit) {
    item.full_name.split("/").takeIf { it.size == 2 }?.let { (o, r) -> onNavigateToRepo(o, r) }
}

@Composable
private fun TsSection(margin: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = margin, vertical = 4.dp)) { content() }
}

/** Section ribbon: eyebrow title, optional serif/grotesk subtitle, hairline. */
@Composable
private fun TsSectionHead(look: StyleLook, title: String, subtitle: String?) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(title, pal.ink, tracking = 1.6f)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(pal.rule))
        }
        subtitle?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                it,
                style = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontWeight = if (jewel) FontWeight.Normal else FontWeight.Medium,
                    fontSize = if (jewel) 14.sp else 12.5.sp,
                    lineHeight = if (jewel) 19.sp else 17.sp,
                    color = pal.secondary,
                ),
            )
        }
    }
}

/** Wraps a legacy Trendshift block in the style's plate so charts sit on a surface. */
@Composable
private fun CuratedTsLegacyPlate(look: StyleLook, content: @Composable () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile)).background(pal.plate).padding(4.dp),
    ) {
        if (jewel) Box(Modifier.clip(RoundedCornerShape(look.shape.tile - 4.dp))) { content() } else content()
    }
}

// ── Ink & Stone masthead ─────────────────────────────────────────────────────

@Composable
private fun InkTsHead(
    look: StyleLook,
    detail: TrendshiftRepoDetail,
    onOpenRepo: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val (owner, name) = splitName(detail.full_name)
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile)).background(pal.plate)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    Haptics.tick(view); onOpenRepo()
                }
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Column {
                MonoLabel(owner.ifBlank { "trendshift" } + " /", pal.secondary, size = 12)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkDisplay(name, pal.ink, Modifier.weight(1f), size = 30, maxLines = 2)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.ts_open_repo), tint = pal.tertiary, modifier = Modifier.size(16.dp))
                }
                // Blue underline — the screen's one editorial accent stroke.
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(44.dp).height(3.dp).background(TsInkBlue, RoundedCornerShape(2.dp)))
                detail.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        desc,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.secondary),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    detail.language?.takeIf { it.isNotBlank() }?.let { lang ->
                        InkLangDot(lang)
                        Spacer(Modifier.width(12.dp))
                    }
                    InkTsMetric(Icons.Outlined.Star, formatCount(detail.stars), TsInkBlue)
                    Spacer(Modifier.width(16.dp))
                    InkTsMetric(Icons.Outlined.CallSplit, formatCount(detail.forks), TsInkForkAmber)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            detail.github_url.takeIf { it.isNotBlank() }?.let { url ->
                CuratedTsPill(look, label = stringResource(R.string.ts_visit_github), filled = true, icon = Icons.AutoMirrored.Outlined.OpenInNew) {
                    onOpenUrl(url)
                }
            }
            if (detail.likes > 0) InkTsCount(Icons.Outlined.FavoriteBorder, detail.likes)
            if (detail.bookmarks > 0) InkTsCount(Icons.Outlined.BookmarkBorder, detail.bookmarks)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun InkLangDot(lang: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(parseColorHex(languageColorHex(lang)) ?: Color.Gray))
        Spacer(Modifier.width(5.dp))
        MonoLabel(lang, Color(0xFF5F6368), size = 12)
    }
}

@Composable
private fun InkTsMetric(icon: ImageVector, value: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            value,
            style = TextStyle(
                fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                color = Color(0xFF111111), fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun InkTsCount(icon: ImageVector, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Color(0xFF5F6368), modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        MonoLabel(formatCount(value), Color(0xFF5F6368), size = 12)
    }
}

// ── Jewel Serif Night masthead ───────────────────────────────────────────────

@Composable
private fun JewelTsHead(
    look: StyleLook,
    detail: TrendshiftRepoDetail,
    onOpenRepo: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val (owner, name) = splitName(detail.full_name)
    val paletteIndex = detail.id.takeIf { it != 0 } ?: (detail.full_name.hashCode() and 0x7fffffff)
    val tone = TsJewelTones[paletteIndex % TsJewelTones.size]
    val blob = look.blobAt(paletteIndex)
    val pop = remember { Animatable(0f) }
    LaunchedEffect(detail.full_name) {
        pop.animateTo(1f, animationSpec = tween(280, easing = LinearOutSlowInEasing))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(tone)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        Haptics.tick(view); onOpenRepo()
                    }
                    .padding(20.dp),
            ) {
                Column(Modifier.padding(end = 36.dp)) {
                    Eyebrow(owner.ifBlank { "trendshift" }, Color.White.copy(alpha = 0.78f), tracking = 1.2f)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        name,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold,
                            fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.2).sp, color = Color.White,
                        ),
                    )
                    detail.description?.takeIf { it.isNotBlank() }?.let { desc ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            desc,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = PlayfairFamily, fontSize = 15.sp, lineHeight = 21.sp,
                                color = Color.White.copy(alpha = 0.86f),
                            ),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        detail.language?.takeIf { it.isNotBlank() }?.let { lang ->
                            Box(Modifier.size(8.dp).clip(CircleShape).background(parseColorHex(languageColorHex(lang)) ?: Color.White.copy(alpha = 0.6f)))
                            Spacer(Modifier.width(6.dp))
                            Text(lang, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.86f)))
                            Spacer(Modifier.width(14.dp))
                        }
                        JewelTsMetric(Icons.Outlined.Star, formatCount(detail.stars))
                        Spacer(Modifier.width(14.dp))
                        JewelTsMetric(Icons.Outlined.CallSplit, formatCount(detail.forks))
                    }
                }
            }
            CornerBlob(
                style = blob,
                size = 44.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp).graphicsLayer {
                    translationX = 12.dp.toPx()
                    translationY = (-14).dp.toPx()
                    scaleX = pop.value
                    scaleY = pop.value
                },
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            detail.github_url.takeIf { it.isNotBlank() }?.let { url ->
                CuratedTsPill(look, label = stringResource(R.string.ts_visit_github), filled = true, icon = Icons.AutoMirrored.Outlined.OpenInNew) {
                    onOpenUrl(url)
                }
            }
            if (detail.likes > 0) JewelTsQuietCount(Icons.Outlined.FavoriteBorder, detail.likes)
            if (detail.bookmarks > 0) JewelTsQuietCount(Icons.Outlined.BookmarkBorder, detail.bookmarks)
        }
    }
}

@Composable
private fun JewelTsMetric(icon: ImageVector, count: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            count,
            style = TextStyle(
                fontFamily = LexendFamily, fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.86f), fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun JewelTsQuietCount(icon: ImageVector, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Color(0xFFB9B6AF), modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        MonoLabel(formatCount(count), Color(0xFFB9B6AF), size = 12)
    }
}

// ── Mentions ─────────────────────────────────────────────────────────────────

@Composable
private fun CuratedTsMentionGroup(
    look: StyleLook,
    day: String,
    list: List<TrendshiftMention>,
    onOpenUrl: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val view = LocalView.current
    val shortDay = TrendshiftDates.shortLabel(day, day.take(4).toIntOrNull() ?: 0)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoLabel(shortDay, if (jewel) pal.ink else pal.secondary, size = 12, weight = FontWeight.SemiBold, tracking = 0.8f)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.ts_mentions_posts, list.size),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(pal.rule))
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile))
                .background(pal.plate)
                .then(if (jewel) Modifier.border(1.dp, pal.rule, RoundedCornerShape(look.shape.tile)) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            list.forEachIndexed { mi, m ->
                if (mi > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(pal.rule))
                Column(Modifier.fillMaxWidth()) {
                    m.content?.takeIf { it.isNotBlank() }?.let { text ->
                        Text(
                            text,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                                fontSize = if (jewel) 15.sp else 13.5.sp,
                                lineHeight = if (jewel) 21.sp else 19.sp,
                                color = if (jewel) pal.ink else pal.ink.copy(alpha = 0.86f),
                            ),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    m.targetUrl()?.let { url ->
                        Row(
                            Modifier.clip(RoundedCornerShape(6.dp)).clickable { Haptics.tick(view); onOpenUrl(url) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.ts_read_full_on, m.platform.uppercase()),
                                style = TextStyle(
                                    fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                                    color = if (jewel) pal.accent else TsInkBlue,
                                ),
                            )
                            m.author_handle?.takeIf { it.isNotBlank() }?.let { handle ->
                                Text(" · @$handle", style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── "You might also like" ────────────────────────────────────────────────────

@Composable
private fun InkTsAlsoRow(look: StyleLook, item: TrendshiftAlsoLike, onClick: () -> Unit) {
    val pal = look.palette
    val view = LocalView.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(look.shape.tile)).background(pal.plate)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                Haptics.tick(view); onClick()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column {
            Text(
                item.full_name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = pal.ink),
            )
            item.description?.takeIf { it.isNotBlank() }?.let { d ->
                Spacer(Modifier.height(3.dp))
                Text(
                    d,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
                )
            }
            Spacer(Modifier.height(8.dp))
            AlsoMeta(item, jewel = false)
        }
    }
}

@Composable
private fun JewelTsAlsoTile(look: StyleLook, item: TrendshiftAlsoLike, index: Int, onClick: () -> Unit) {
    val view = LocalView.current
    val tone = TsJewelTones[(index + 1) % TsJewelTones.size]
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tone)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                Haptics.tick(view); onClick()
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column {
            Text(
                item.full_name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Color.White),
            )
            item.description?.takeIf { it.isNotBlank() }?.let { d ->
                Spacer(Modifier.height(4.dp))
                Text(
                    d,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = PlayfairFamily, fontSize = 14.sp, lineHeight = 19.sp, color = Color.White.copy(alpha = 0.84f)),
                )
            }
            Spacer(Modifier.height(12.dp))
            AlsoMeta(item, jewel = true)
        }
    }
}

@Composable
private fun AlsoMeta(item: TrendshiftAlsoLike, jewel: Boolean) {
    val fg = if (jewel) Color.White.copy(alpha = 0.86f) else Color(0xFF5F6368)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item.language?.takeIf { it.isNotBlank() }?.let { lang ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val c = parseColorHex(item.language_color) ?: parseColorHex(languageColorHex(lang))
                Box(Modifier.size(8.dp).clip(CircleShape).background(c ?: fg))
                Spacer(Modifier.width(4.dp))
                Text(lang, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = fg))
            }
        }
        item.displayStars()?.let { stars ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Star, contentDescription = null, tint = if (jewel) fg else TsInkBlue, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text(stars, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = fg, fontFeatureSettings = "tnum"))
            }
        }
    }
}

// ── Small controls (same geometry as the other curated screens) ──────────────

@Composable
private fun CuratedTsCircle(look: StyleLook, icon: ImageVector, description: String, filled: Boolean = false, onClick: () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val bg = when {
        filled && jewel -> pal.inverted
        jewel -> Color.Transparent
        else -> pal.well
    }
    val tint = if (filled && jewel) pal.onInverted else pal.ink
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.then(if (jewel && !filled) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .size(38.dp).clip(shape).background(bg, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedTsPill(
    look: StyleLook,
    label: String,
    filled: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = when {
        filled -> pal.inverted
        jewel -> Color.Transparent
        else -> pal.plate
    }
    val fg = if (filled) pal.onInverted else pal.ink
    val view = LocalView.current
    Row(
        Modifier.then(if (jewel && !filled) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clip(shape).background(bg, shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                Haptics.tick(view); onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            maxLines = 1,
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = fg,
            ),
        )
    }
}

private fun splitName(full: String): Pair<String, String> {
    val parts = full.split("/", limit = 2)
    return if (parts.size == 2) parts[0] to parts[1] else "" to full
}
