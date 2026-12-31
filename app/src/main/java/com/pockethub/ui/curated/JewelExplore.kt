package com.pockethub.ui.curated

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.pockethub.R
import com.pockethub.data.remote.feed.DiscoverItem
import com.pockethub.data.remote.feed.FeedSourceOption
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex
import com.pockethub.ui.explore.ExploreSection
import com.pockethub.ui.explore.ExploreViewModel
import com.pockethub.ui.explore.KOMI_CATEGORIES
import com.pockethub.ui.explore.KOMI_DISCOVER_PLATFORMS
import com.pockethub.ui.explore.KOMI_PLATFORMS
import com.pockethub.ui.explore.LANGUAGES
import com.pockethub.ui.explore.TIME_RANGES
import com.pockethub.ui.explore.komiCategoryLabel
import com.pockethub.ui.explore.komiPlatformLabel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.Motion
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.blobAt
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Jewel Serif Night — deep jewel tile tones (style card `jewel-*`). Tiles are
 * the only place these appear; neutral panels carry everything else.
 */
private val JewelTeal = Color(0xFF0F4A47)
private val JewelViolet = Color(0xFF6B4FA3)
private val JewelPlum = Color(0xFF7A3858)
private val JewelNavy = Color(0xFF0B294A)
private val JewelTileTones = listOf(JewelTeal, JewelViolet, JewelPlum, JewelNavy)

/** Hairline divider: white 14 %. */
private val JewelHairline = Color(0x24FFFFFF)

/**
 * Jewel Serif Night explore screen — "The gallery wall after closing time".
 *
 * Composition: eyebrow chrome → two-voice serif display (italic lead + one
 * upright, yellow payload word) → one white pill (the single inverted block)
 * as the section switcher → small eyebrow filter tabs → a vertical stack of
 * jewel tiles, each carrying one flat organic blob overhanging its top-right
 * corner. Headline numerals stay tabular grotesk, never serif.
 */
@Composable
fun JewelExploreScreen(
    vm: ExploreViewModel,
    look: StyleLook,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToFeedSources: () -> Unit,
    onNavigateToTrendshiftRepo: (Int) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val section by vm.section.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val trending by vm.trending.collectAsStateWithLifecycle()
    val featured by vm.featured.collectAsStateWithLifecycle()
    val isGuest by vm.isGuest.collectAsStateWithLifecycle()
    val feed by vm.feed.collectAsStateWithLifecycle()
    val feedAvailable by vm.feedAvailable.collectAsStateWithLifecycle()
    val selectedLang by vm.trendingLang.collectAsStateWithLifecycle()
    val selectedRange by vm.trendingRange.collectAsStateWithLifecycle()
    val komiCategory by vm.komiCategory.collectAsStateWithLifecycle()
    val komiPlatform by vm.komiPlatform.collectAsStateWithLifecycle()
    val trendingSource by vm.trendingSourceOption.collectAsStateWithLifecycle()
    val featuredSource by vm.featuredSourceOption.collectAsStateWithLifecycle()
    val pinnedRepos by vm.pinnedRepos.collectAsStateWithLifecycle()
    // Hoisted out of the trendshift toolbar's lazy item: state remembered
    // inside an item lambda dies the moment the toolbar scrolls off screen.
    var showTrendshiftLanguages by remember { mutableStateOf(false) }
    val tsPeriodId by vm.trendshiftPeriod.collectAsStateWithLifecycle()
    val tsLang by vm.trendshiftLanguage.collectAsStateWithLifecycle()
    val tsDate by vm.trendshiftDate.collectAsStateWithLifecycle()

    val pal = look.palette
    val view = LocalView.current
    val items: List<DiscoverItem> = when (section) {
        ExploreSection.TRENDING -> trending
        ExploreSection.FEATURED -> featured
        else -> emptyList()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(pal.canvas),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 132.dp),
    ) {
        item(key = "jewel_header") {
            Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("pockethub showroom", pal.ink, tracking = 1.4f)
                    Spacer(Modifier.weight(1f))
                    JewelIconButton(Icons.Outlined.Search) { onNavigateToSearch() }
                    Spacer(Modifier.width(10.dp))
                    Eyebrow(jewelSourceName(
                        when (section) {
                            ExploreSection.TRENDING -> trendingSource
                            ExploreSection.FEATURED -> featuredSource
                            else -> trendingSource
                        }
                    ), pal.tertiary, tracking = 1.4f)
                }
                Spacer(Modifier.height(22.dp))
                when (section) {
                    ExploreSection.FEATURED -> JewelHeadline("Curated ", "gems", pal.accent, pal.ink, tail = ", picked by hand", size = 34)
                    ExploreSection.FOLLOWING -> JewelHeadline("From people ", "you follow", pal.accent, pal.ink, size = 34)
                    else -> JewelHeadline("Find your next ", "gem", pal.accent, pal.ink, size = 34)
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        item(key = "jewel_switcher") {
            JewelSectionPill(
                section = section,
                isGuest = isGuest,
                onPick = { if (it != section) { Haptics.tick(view); vm.switchSection(it) } },
            )
        }

        item(key = "jewel_filters") {
            Column {
                if (section == ExploreSection.TRENDING) {
                    when {
                        trendingSource.name == "KOMI_DISCOVER" -> JewelFilterTabs(KOMI_DISCOVER_PLATFORMS, komiPlatform) { p ->
                            vm.setKomiFilters(komiCategory, p)
                        }
                        trendingSource.name == "KOMI_TOP_CHARTS" -> {
                            JewelFilterTabs(KOMI_CATEGORIES, komiCategory) { c -> vm.setKomiFilters(c, komiPlatform) }
                            JewelFilterTabs(KOMI_PLATFORMS, komiPlatform) { p -> vm.setKomiFilters(komiCategory, p) }
                        }
                        trendingSource.supportsTrendingFilters -> {
                            JewelFilterTabs(LANGUAGES, selectedLang) { l -> vm.setTrendingFilters(l, selectedRange) }
                            JewelFilterTabs(TIME_RANGES, selectedRange) { r -> vm.setTrendingFilters(selectedLang, r) }
                        }
                    }
                }
            }
        }

        if (pinnedRepos.isNotEmpty()) {
            item(key = "pinned_strip") {
                CuratedPinnedStrip(pinnedRepos, look) { o, r -> onNavigateToRepo(o, r) }
            }
        }

        if (section == ExploreSection.FEATURED && featuredSource == FeedSourceOption.TRENDSHIFT) {
            item(key = "ts_toolbar") {
                com.pockethub.ui.explore.TrendshiftToolbar(
                    period = com.pockethub.data.remote.feed.TrendshiftPeriod.fromId(tsPeriodId),
                    dateKey = tsDate,
                    language = tsLang,
                    onPickPeriod = { p -> vm.setTrendshiftPeriod(p.id, tsLang) },
                    onPickDate = { k -> vm.setTrendshiftFilters(tsPeriodId, tsLang, k) },
                    onOpenLanguages = { showTrendshiftLanguages = true },
                )
                if (showTrendshiftLanguages) {
                    com.pockethub.ui.explore.TrendshiftLanguageSheet(
                        current = tsLang,
                        onPick = { lang ->
                            showTrendshiftLanguages = false
                            vm.setTrendshiftFilters(tsPeriodId, lang, tsDate)
                        },
                        onDismiss = { showTrendshiftLanguages = false },
                    )
                }
            }
        }

        if (section != ExploreSection.FOLLOWING) {
            when {
                isLoading && items.isEmpty() -> items(3, key = { "jsk_$it" }) { JewelTileSkeleton() }
                error != null && items.isEmpty() -> item(key = "jewel_err") {
                    Column(Modifier.fillMaxWidth().padding(24.dp)) {
                        Text(
                            stringResource(R.string.curated_jewel_light_out),
                            color = pal.ink,
                            style = TextStyle(fontFamily = PlayfairFamily, fontSize = 22.sp, lineHeight = 29.sp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(error ?: "", color = pal.secondary, style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.action_retry),
                            color = pal.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { vm.refresh() },
                        )
                    }
                }
                items.isEmpty() -> item(key = "jewel_empty") {
                    Column(Modifier.fillMaxWidth().padding(24.dp)) {
                        Text(
                            stringResource(R.string.curated_jewel_wall_empty),
                            color = pal.secondary,
                            style = TextStyle(fontFamily = PlayfairFamily, fontSize = 22.sp, lineHeight = 29.sp),
                        )
                    }
                }
                else -> itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                    JewelTile(
                        item = item,
                        index = index,
                        look = look,
                        onClick = {
                            val tsId = item.trendshiftId
                            if (tsId != null) onNavigateToTrendshiftRepo(tsId) else onNavigateToRepo(item.owner, item.repo)
                        },
                        onOwnerClick = { onNavigateToUser(item.owner) },
                    )
                }
            }
        }

        if (section == ExploreSection.FOLLOWING) {
            when {
                isLoading && feed.isEmpty() -> items(3, key = { "jfeed_sk_$it" }) { JewelTileSkeleton() }
                !feedAvailable -> item(key = "jfeed_unavailable") {
                    Text(
                        stringResource(R.string.curated_feed_unavailable),
                        color = pal.secondary,
                        style = TextStyle(fontFamily = PlayfairFamily, fontSize = 17.sp),
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                error != null && feed.isEmpty() -> item(key = "jfeed_err") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text(error ?: "", color = pal.secondary, style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.action_retry),
                            color = pal.accent,
                            modifier = Modifier.clickable { vm.refresh() },
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                        )
                    }
                }
                feed.isEmpty() -> item(key = "jfeed_empty") {
                    Text(
                        stringResource(R.string.curated_feed_empty),
                        color = pal.secondary,
                        style = TextStyle(fontFamily = PlayfairFamily, fontSize = 17.sp),
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                else -> itemsIndexed(feed, key = { _, it -> it.id }) { index, ev ->
                    CuratedFeedEventCard(
                        ev = ev,
                        index = index,
                        look = look,
                        onNavigateToRepo = onNavigateToRepo,
                        onNavigateToUser = onNavigateToUser,
                    )
                }
            }
        }

        item(key = "jewel_footer") {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    "— end of the show —",
                    style = TextStyle(fontFamily = PlayfairFamily, fontSize = 14.sp, color = pal.tertiary),
                )
            }
        }
    }
}

/**
 * Small ghost icon button for the Jewel masthead chrome: no fill, just a
 * quiet glyph that ticks the cursor on tap. Sits beside the source eyebrow
 * so search and settings are reachable without the legacy toolbar.
 */
@Composable
private fun JewelIconButton(icon: ImageVector, onClick: () -> Unit) {
    val view = LocalView.current
    val tint = JewelPalette.ink
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { Haptics.tick(view); onClick() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** The one white pill on the screen: segment switcher with black label. */
@Composable
private fun JewelSectionPill(
    section: ExploreSection,
    isGuest: Boolean,
    onPick: (ExploreSection) -> Unit,
) {
    val tabs = buildList {
        add(ExploreSection.TRENDING to "Trending")
        add(ExploreSection.FEATURED to "Featured")
        if (!isGuest) add(ExploreSection.FOLLOWING to "Following")
    }
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { (value, label) ->
            val selected = value == section
            Box(
                Modifier.weight(1f).height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Color(0xFF000000) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onPick(value) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = if (selected) Color.White else Color(0xFF5F6368),
                    ),
                )
            }
        }
    }
}

/** Small eyebrow filter row — selected white, others tertiary; no boxes. */
@Composable
private fun JewelFilterTabs(options: List<String>, selected: String, onPick: (String) -> Unit) {
    val pal = JewelPalette
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        contentPadding = PaddingValues(vertical = 6.dp),
    ) {
        items(options.size) { index ->
            val option = options[index]
            val isSelected = option == selected
            val label = when (options) {
                KOMI_CATEGORIES -> komiCategoryLabel(option)
                KOMI_PLATFORMS -> komiPlatformLabel(option)
                KOMI_DISCOVER_PLATFORMS -> if (option == "all") "All" else komiPlatformLabel(option)
                TIME_RANGES -> jewelRangeLabel(option)
                else -> option
            }
            val tint by animateColorAsState(
                targetValue = if (isSelected) pal.ink else pal.tertiary,
                animationSpec = tween(180),
                label = "jewel_filter_tint",
            )
            Eyebrow(
                text = label,
                color = tint,
                tracking = 1.4f,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPick(option) }
                    .padding(horizontal = 2.dp, vertical = 6.dp),
            )
        }
    }
}

private object JewelPalette {
    val ink = Color(0xFFFFFFFF)
    val tertiary = Color(0xFF77746E)
}

/**
 * A jewel tile: deep jewel-tone plate, serif title, one flat blob overhanging
 * the top-right corner (colour + shape = its theme). Bottom floor strip holds
 * the tabular grotesk metrics.
 */
@Composable
private fun JewelTile(
    item: DiscoverItem,
    index: Int,
    look: StyleLook,
    onClick: () -> Unit,
    onOwnerClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val view = LocalView.current
    val tone = JewelTileTones[index % JewelTileTones.size]
    val blob = look.blobAt(index)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = Motion.Lift,
        label = "jewel_tile_press",
    )
    // The blob eases in with a small overshoot when the tile composes.
    val blobPop = remember { Animatable(0f) }
    LaunchedEffect(item.id) {
        blobPop.animateTo(1f, animationSpec = tween(260 + (index % 4) * look.staggerMs, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    Box(modifier.fillMaxWidth().padding(top = 14.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(30.dp))
                .background(tone)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(20.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.owner,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.78f)),
                        modifier = Modifier.clickable(onClick = onOwnerClick),
                    )
                    Spacer(Modifier.weight(1f))
                    val delta = item.starDelta?.let { it.delta.takeIf { d -> d != 0 } }
                    if (delta != null) {
                        Text(
                            "+${jewelFormatCount(delta.toLong())} /wk",
                            style = TextStyle(
                                fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f), fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    item.repo,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = PlayfairFamily, fontWeight = FontWeight.SemiBold,
                        fontSize = 25.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp, color = Color.White,
                    ),
                    // Shared element: the serif name flies into the Jewel masthead.
                    modifier = Modifier
                        .sharedElementFor(CuratedSharedKeys.repo("${item.owner}/${item.repo}"), 8.dp)
                        .padding(end = 44.dp),
                )
                if (!item.description.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        item.description,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = PlayfairFamily, fontSize = 15.sp, lineHeight = 21.sp,
                            color = Color.White.copy(alpha = 0.86f),
                        ),
                        modifier = Modifier.padding(end = 44.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val lang = item.language
                    if (lang != null) {
                        Box(
                            Modifier.size(8.dp).clip(CircleShape)
                                .background(parseColorHex(languageColorHex(lang)) ?: Color.White.copy(alpha = 0.6f)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(lang, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.86f)))
                        Spacer(Modifier.width(14.dp))
                    }
                    JewelMetric(Icons.Outlined.Star, jewelFormatCount(item.stars.toLong()))
                    Spacer(Modifier.width(14.dp))
                    JewelMetric(Icons.Outlined.CallSplit, jewelFormatCount(item.forks.toLong()))
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Outlined.BookmarkBorder,
                        contentDescription = stringResource(R.string.curated_action_save),
                        tint = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(18.dp).clickable { Haptics.tick(view) },
                    )
                }
            }
        }
        // The corner blob sits on the tile edge, overhanging the top-right by 14dp.
        CornerBlob(
            style = blob,
            size = 44.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 0.dp, end = 14.dp)
                .graphicsLayer {
                    translationX = 12.dp.toPx()
                    translationY = (-14).dp.toPx()
                    scaleX = blobPop.value
                    scaleY = blobPop.value
                },
        )
    }
}

@Composable
private fun JewelMetric(icon: ImageVector, count: String) {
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
private fun JewelTileSkeleton() {
    Box(
        Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF1F1F1F)),
    )
}

private fun jewelRangeLabel(range: String): String = when (range) {
    "Weekly" -> "Weekly"
    "Monthly" -> "Monthly"
    else -> "Daily"
}

private fun jewelFormatCount(value: Long): String = when {
    value >= 1_000_000 -> "%.1fM".format(value / 1_000_000.0)
    value >= 10_000 -> "%.0fk".format(value / 1_000.0)
    value >= 1_000 -> "%.1fk".format(value / 1_000.0)
    else -> value.toString()
}

private fun jewelSourceName(source: FeedSourceOption): String = when (source) {
    FeedSourceOption.GITHUB_SEARCH -> "GitHub Search"
    FeedSourceOption.GITHUB_TRENDING_API -> "GitHub Trending"
    FeedSourceOption.KOMI_TOP_CHARTS -> "Komi Top Charts"
    FeedSourceOption.KOMI_DISCOVER -> "Komi Discover"
    FeedSourceOption.TRENDSHIFT -> "Trendshift"
    FeedSourceOption.HACKER_NEWS_SHOWHN -> "Show HN"
    FeedSourceOption.NPM_REGISTRY -> "npm"
    FeedSourceOption.LOBSTERS -> "Lobsters"
    FeedSourceOption.REDDIT_TOP -> "Reddit"
    FeedSourceOption.GITHUB_EVENTS -> "GitHub Events"
}
