package com.pockethub.ui.curated

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.pockethub.R
import com.pockethub.data.remote.feed.DiscoverItem
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.explore.KOMI_CATEGORIES
import com.pockethub.ui.explore.KOMI_DISCOVER_PLATFORMS
import com.pockethub.ui.explore.KOMI_PLATFORMS
import com.pockethub.ui.explore.LANGUAGES
import com.pockethub.ui.explore.TIME_RANGES
import com.pockethub.ui.explore.ExploreSection
import com.pockethub.ui.explore.ExploreViewModel
import com.pockethub.data.remote.feed.FeedSourceOption
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex
import com.pockethub.ui.explore.komiCategoryLabel
import com.pockethub.ui.explore.komiPlatformLabel
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.Motion
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.look
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ink & Stone metric palette: blue for stars, amber for forks. */
private val STAR_BLUE = Color(0xFF2563EB)
private val FORK_AMBER = Color(0xFFD97706)

/**
 * Ink & Stone explore screen — "Find your next big departure".
 *
 * Layout: Masthead (display headline with its one blue underline) → a 2-up
 * stat plate (blue Stars / amber Forks) → a segmented model-selector row
 * (Trending / Featured / Following) → the quiet source line → filter pills
 * → cards whose glyph actions sit *below* the plate in a 3-up icon row.
 */
@Composable
fun InkExploreScreen(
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
    val feed by vm.feed.collectAsStateWithLifecycle()
    val feedAvailable by vm.feedAvailable.collectAsStateWithLifecycle()
    val isGuest by vm.isGuest.collectAsStateWithLifecycle()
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
    val view = androidx.compose.ui.platform.LocalView.current
    val items: List<DiscoverItem> = when (section) {
        ExploreSection.TRENDING -> trending
        ExploreSection.FEATURED -> featured
        else -> emptyList()
    }
    val totalStars = remember(items) { items.sumOf { it.stars.toLong() } }
    val totalForks = remember(items) { items.sumOf { it.forks.toLong() } }
    val languageCount = remember(items) { items.mapNotNull { it.language }.distinct().size }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(pal.canvas),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "ink_header") {
            Column(Modifier.statusBarsPadding().padding(horizontal = 22.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("pockethub · field notes", pal.secondary, tracking = trackLabel())
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(pal.well)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { Haptics.tick(view); onNavigateToSearch() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = pal.ink, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(pal.well)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { Haptics.tick(view); onNavigateToSettings() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = pal.ink, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(22.dp))
                InkDisplay(
                    text = when (section) {
                        ExploreSection.FEATURED -> "Curated picks,\nnot the noise."
                        ExploreSection.FOLLOWING -> "From the people\nyou follow."
                        else -> "Find your next\nbig departure."
                    },
                    color = pal.ink,
                    size = 34,
                )
                Spacer(Modifier.height(10.dp))
                // The single electric-blue underline — signature of Ink & Stone.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .width(96.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(STAR_BLUE),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendLike(STAR_BLUE, "stars in view", formatCount(totalStars))
                    Spacer(Modifier.width(18.dp))
                    LegendLike(FORK_AMBER, "forks", formatCount(totalForks))
                    Spacer(Modifier.width(18.dp))
                    LegendLike(pal.ink, "languages", languageCount.toString())
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        item(key = "ink_sections") {
            InkSectionPicker(
                section = section,
                isGuest = isGuest,
                look = look,
                onPick = { vm.switchSection(it) },
            )
            Spacer(Modifier.height(6.dp))
            SourceLine(
                label = sourceDisplayName(
                    when (section) {
                        ExploreSection.TRENDING -> trendingSource
                        ExploreSection.FEATURED -> featuredSource
                        else -> trendingSource
                    }
                ),
                changeLabel = "Change source",
                look = look,
                onClick = onNavigateToFeedSources,
            )
        }

        if (pinnedRepos.isNotEmpty()) {
            item(key = "pinned_strip") {
                CuratedPinnedStrip(pinnedRepos, look) { o, r -> onNavigateToRepo(o, r) }
            }
        }

        // Filter pills per source, same data wiring as the legacy Explore screen.
        if (section == ExploreSection.TRENDING) {
            when {
                trendingSource.name == "KOMI_DISCOVER" -> item(key = "pills_platform") {
                    InkPillRow(KOMI_DISCOVER_PLATFORMS, komiPlatform, look) { platform ->
                        vm.setKomiFilters(komiCategory, platform)
                    }
                }
                trendingSource.name == "KOMI_TOP_CHARTS" -> {
                    item(key = "pills_cat") {
                        InkPillRow(KOMI_CATEGORIES, komiCategory, look) { c -> vm.setKomiFilters(c, komiPlatform) }
                    }
                    item(key = "pills_platform") {
                        InkPillRow(KOMI_PLATFORMS, komiPlatform, look) { p -> vm.setKomiFilters(komiCategory, p) }
                    }
                }
                trendingSource.supportsTrendingFilters -> {
                    item(key = "pills_lang") {
                        InkPillRow(LANGUAGES, selectedLang, look) { l -> vm.setTrendingFilters(l, selectedRange) }
                    }
                    item(key = "pills_range") {
                        InkPillRow(TIME_RANGES, selectedRange, look) { r -> vm.setTrendingFilters(selectedLang, r) }
                    }
                }
            }
        }

        if (section == ExploreSection.FOLLOWING) {
            when {
                isLoading && feed.isEmpty() -> items(6, key = { "sk_feed_$it" }) { InkFeedSkeleton(look) }
                !feedAvailable -> item(key = "feed_unavailable") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.following_feed_unavailable_title), color = pal.secondary)
                    }
                }
                error != null && feed.isEmpty() -> item(key = "feed_err") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error ?: "", color = pal.secondary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.action_retry),
                            color = STAR_BLUE,
                            modifier = Modifier.clickable { vm.refresh() },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                feed.isEmpty() -> item(key = "feed_empty") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.feed_empty_subtitle), color = pal.secondary)
                    }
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
        } else {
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
            when {
                isLoading && items.isEmpty() -> items(6, key = { "sk_$it" }) { InkCardSkeleton(look) }
                error != null && items.isEmpty() -> item(key = "err") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error ?: "", color = pal.secondary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.action_retry),
                            color = STAR_BLUE,
                            modifier = Modifier.clickable { vm.refresh() },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                items.isEmpty() -> item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.curated_explore_empty), color = pal.secondary)
                    }
                }
                else -> itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                    InkRepoCard(
                        item = item,
                        rank = index + 1,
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

        item(key = "ink_footer") {
            Column(
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "— that's the whole list —",
                    style = TextStyle(
                        fontFamily = LexendFamily, fontStyle = FontStyle.Italic,
                        fontSize = 13.sp, color = pal.tertiary,
                    ),
                )
            }
        }
    }
}

private fun trackLabel(): Float = 1.2f

/** Small legend/stat with a coloured mark; the Ink stat plate lives in the masthead. */
@Composable
private fun LegendLike(mark: Color, label: String, count: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(mark))
        Spacer(Modifier.width(6.dp))
        Text(
            count,
            style = TextStyle(
                fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp, color = Color(0xFF0A0A0B), fontFeatureSettings = "tnum",
            ),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = Color(0xFF5F6368)))
    }
}

/** Trend/shared segmented model picker. */
@Composable
private fun InkSectionPicker(
    section: ExploreSection,
    isGuest: Boolean,
    look: StyleLook,
    onPick: (ExploreSection) -> Unit,
) {
    val pal = look.palette
    val tabs = buildList {
        add(ExploreSection.TRENDING to "Trending")
        add(ExploreSection.FEATURED to "Featured")
        if (!isGuest) add(ExploreSection.FOLLOWING to "Following")
    }
    val view = androidx.compose.ui.platform.LocalView.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(44.dp)
            .clip(RoundedCornerShape(22.dp)).background(pal.well).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { (value, label) ->
            val selected = value == section
            val weight = Modifier.weight(1f)
            Box(
                weight.height(36.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (selected) Color(0xFF0A0A0B) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (!selected) { Haptics.tick(view); onPick(value) } },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = TextStyle(
                        fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp, color = if (selected) Color.White else pal.secondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SourceLine(label: String, changeLabel: String, look: StyleLook, onClick: () -> Unit) {
    val pal = look.palette
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(pal.ink))
        Spacer(Modifier.width(7.dp))
        Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary))
        Spacer(Modifier.weight(1f))
        Text(changeLabel, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = STAR_BLUE))
    }
}

@Composable
private fun InkPillRow(
    options: List<String>,
    selected: String,
    look: StyleLook,
    onPick: (String) -> Unit,
) {
    val pal = look.palette
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 10.dp),
    ) {
        items(options.size) { index ->
            val option = options[index]
            val isSelected = option == selected
            val label = when (options) {
                KOMI_CATEGORIES -> komiCategoryLabel(option)
                KOMI_PLATFORMS -> komiPlatformLabel(option)
                KOMI_DISCOVER_PLATFORMS -> if (option == "all") "All" else komiPlatformLabel(option)
                TIME_RANGES -> rangeDisplayLabel(option)
                else -> option
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) pal.ink else pal.well)
                    .clickable { onPick(option) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    label,
                    style = TextStyle(
                        fontFamily = LexendFamily, fontWeight = FontWeight.Medium,
                        fontSize = 12.sp, color = if (isSelected) pal.canvas else pal.ink,
                    ),
                )
            }
        }
    }
}

/**
 * Ink & Stone repo card: a white plate with a ghost rank numeral, a yellow
 * rounded-square monogram when no avatar is available, a bold repo name, one
 * description line, and a 3-up glyph action row sit *below* the plate.
 */
@Composable
fun InkRepoCard(
    item: DiscoverItem,
    rank: Int,
    look: StyleLook,
    onClick: () -> Unit,
    onOwnerClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val view = androidx.compose.ui.platform.LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.982f else 1f,
        animationSpec = Motion.PressIn,
        label = "ink_card_press",
    )
    val elevation by animateDpAsState(
        targetValue = if (pressed) 1.dp else 4.dp,
        animationSpec = androidx.compose.animation.core.tween(180),
        label = "ink_card_lift",
    )
    val lift by androidx.compose.animation.animateColorAsState(
        targetValue = if (pressed) pal.well else Color.Transparent,
        animationSpec = androidx.compose.animation.core.tween(160),
        label = "ink_glyph_press",
    )
    Column(modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 0.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .sharedPlateFor(CuratedSharedKeys.repoPlate("${item.owner}/${item.repo}"), 20.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = elevation,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Color(0x14101014),
                    spotColor = Color(0x24101014),
                )
                .clip(RoundedCornerShape(20.dp))
                .background(pal.plate)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
        ) {
            // Ghost rank numeral behind the top-left corner of the plate.
            Text(
                text = rank.toString().padStart(2, '0'),
                modifier = Modifier.align(Alignment.TopStart).graphicsLayer { translationX = -4.dp.toPx(); translationY = -6.dp.toPx() },
                style = TextStyle(
                    fontFamily = LexendFamily, fontWeight = FontWeight.ExtraBold,
                    fontSize = 44.sp, letterSpacing = (-1).sp, color = Color(0x0F0A0A0B),
                ),
            )
            Column(Modifier.padding(start = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp)) {
                        if (!item.ownerAvatarUrl.isNullOrBlank()) {
                            PhAsyncImage(
                                model = item.ownerAvatarUrl,
                                contentDescription = item.owner,
                                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).clickable(onClick = onOwnerClick),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        } else {
                            Box(
                                Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFF5D547)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    (item.owner.firstOrNull() ?: '·').uppercase(),
                                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0A0A0B)),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            item.repo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = LexendFamily, fontWeight = FontWeight.Bold,
                                fontSize = 17.sp, letterSpacing = (-0.2).sp, color = pal.ink,
                            ),
                            // Shared element: flies into the repo masthead.
                            modifier = Modifier.sharedElementFor(
                                CuratedSharedKeys.repo("${item.owner}/${item.repo}"), 6.dp,
                            ),
                        )
                        Text(
                            item.owner,
                            maxLines = 1,
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    val delta = item.starDelta?.let { it.delta.takeIf { d -> d != 0 } }
                    if (delta != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "+${formatCount(delta.toLong())}",
                                style = TextStyle(
                                    fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp, color = STAR_BLUE, fontFeatureSettings = "tnum",
                                ),
                            )
                            Text(" /wk", style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary))
                        }
                    }
                }
                if (!item.description.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        item.description,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary,
                        ),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.language != null) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background((parseColorHex(languageColorHex(item.language)) ?: pal.tertiary)))
                        Spacer(Modifier.width(6.dp))
                        Text(item.language, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary))
                        Spacer(Modifier.width(12.dp))
                    }
                    item.topics.take(2).forEach { topic ->
                        Text(
                            "#$topic",
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.tertiary),
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Glyph row *outside* the plate: three inks (star / fork / bookmark).
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val glyphBg = if (pressed) lift else pal.well
            InkGlyph(
                count = formatCount(item.stars.toLong()),
                tint = STAR_BLUE,
                bg = glyphBg,
                icon = Icons.Outlined.Star,
                onClick = { Haptics.tick(view) },
            )
            Spacer(Modifier.width(8.dp))
            InkGlyph(
                count = formatCount(item.forks.toLong()),
                tint = FORK_AMBER,
                bg = glyphBg,
                icon = Icons.Outlined.CallSplit,
                onClick = { Haptics.tick(view) },
            )
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 4.dp),
            ) {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = pal.secondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.curated_action_save), style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary))
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(pal.rule))
        Spacer(Modifier.height(12.dp))
    }
}

/** One glyph ink: disc tint + tabular count. */
@Composable
private fun InkGlyph(
    count: String,
    tint: Color,
    bg: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            count,
            style = TextStyle(
                fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp, color = tint, fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun InkCardSkeleton(look: StyleLook) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp)) {
        Box(
            Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(20.dp)).background(pal.plate),
        )
    }
}

private fun rangeDisplayLabel(range: String): String = when (range) {
    "Weekly" -> "Weekly"
    "Monthly" -> "Monthly"
    else -> "Daily"
}

private fun formatCount(value: Long): String = when {
    value >= 1_000_000 -> "%.1fM".format(value / 1_000_000.0)
    value >= 10_000 -> "%.0fk".format(value / 1_000.0)
    value >= 1_000 -> "%.1fk".format(value / 1_000.0)
    else -> value.toString()
}

private fun sourceDisplayName(source: FeedSourceOption): String = when (source) {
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

/** Skeleton row for the following feed — same paper plate as [InkCardSkeleton]. */
@Composable
private fun InkFeedSkeleton(look: StyleLook) = InkCardSkeleton(look)
