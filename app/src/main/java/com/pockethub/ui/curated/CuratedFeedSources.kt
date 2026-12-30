package com.pockethub.ui.curated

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.feed.FeedSourceConfig
import com.pockethub.data.remote.feed.FeedSourceOption
import com.pockethub.data.remote.feed.FeedTab
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.settings.FeedSourcesViewModel
import com.pockethub.ui.settings.optionDescription
import com.pockethub.ui.settings.optionDisplayName
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated feed-source picker — the Ink & Stone / Jewel Serif Night chrome for
 * [FeedSourcesScreen]. Selection state and persistence stay in the legacy
 * [FeedSourcesViewModel]; the GitHub Search option panel is re-skinned with
 * curated fields/chips instead of Material OutlinedTextField/FilterChip.
 */
@Composable
fun CuratedFeedSourcesScreen(
    look: StyleLook,
    onBack: () -> Unit,
    vm: FeedSourcesViewModel,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val trendingCfg by vm.trendingConfig.collectAsStateWithLifecycle()
    val featuredCfg by vm.featuredConfig.collectAsStateWithLifecycle()
    val view = LocalView.current

    Column(
        Modifier
            .fillMaxSize()
            .background(pal.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
    ) {
        // ── Masthead ──────────────────────────────────────────────────────────
        Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).padding(top = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CuratedFeedCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack) { Haptics.tick(view); onBack() }
                Spacer(Modifier.width(10.dp))
                Eyebrow(
                    if (jewel) "pockethub · sources" else "pockethub · notebook",
                    if (jewel) pal.tertiary else pal.secondary,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (jewel) {
                JewelHeadline(
                    lead = stringResource(R.string.curated_feed_lead),
                    payload = stringResource(R.string.curated_feed_payload),
                    payloadColor = pal.accent,
                    color = pal.ink,
                    size = 30,
                    maxLines = 2,
                )
            } else {
                InkDisplay(stringResource(R.string.feed_sources), pal.ink, size = 30, maxLines = 3)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.width(48.dp).height(3.dp).background(pal.accent, RoundedCornerShape(2.dp)))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.feed_sources_intro),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 17.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(6.dp))
        }

        // ── Trending ──────────────────────────────────────────────────────────
        CuratedFeedSectionHeader(look, stringResource(R.string.section_trending))
        CuratedFeedSourceGroup(
            look = look,
            config = trendingCfg,
            options = FeedSourceOption.optionsFor(FeedTab.TRENDING),
            onSelect = { src -> Haptics.tick(view); vm.selectSource(FeedTab.TRENDING, src, "") },
            onGithubOptionsChange = { sort, min, max, archived -> vm.setGithubOptions(FeedTab.TRENDING, sort, min, max, archived) },
            onReset = { vm.resetTab(FeedTab.TRENDING) },
        )

        // ── Featured ──────────────────────────────────────────────────────────
        Spacer(Modifier.height(8.dp))
        CuratedFeedSectionHeader(look, stringResource(R.string.section_featured))
        CuratedFeedSourceGroup(
            look = look,
            config = featuredCfg,
            options = FeedSourceOption.optionsFor(FeedTab.FEATURED),
            onSelect = { src -> Haptics.tick(view); vm.selectSource(FeedTab.FEATURED, src, "") },
            onGithubOptionsChange = { sort, min, max, archived -> vm.setGithubOptions(FeedTab.FEATURED, sort, min, max, archived) },
            onReset = { vm.resetTab(FeedTab.FEATURED) },
        )
    }
}

// ── Masthead pieces ───────────────────────────────────────────────────────────

@Composable
private fun CuratedFeedCircleButton(look: StyleLook, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .background(if (jewel) Color.Transparent else pal.well, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(R.string.action_back), tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedFeedSectionHeader(look: StyleLook, title: String) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (jewel) {
            Eyebrow(title, pal.tertiary)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(0.5.dp).background(pal.rule))
        } else {
            Eyebrow(title, pal.ink)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(pal.ink))
        }
    }
}

// ── Source groups ─────────────────────────────────────────────────────────────

@Composable
private fun CuratedFeedSourceGroup(
    look: StyleLook,
    config: FeedSourceConfig,
    options: List<FeedSourceOption>,
    onSelect: (FeedSourceOption) -> Unit,
    onGithubOptionsChange: (String, Int, Int, Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val selected = FeedSourceOption.fromId(config.sourceId)

    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        options.forEachIndexed { index, option ->
            val isCurrent = option == selected
            CuratedFeedOptionRow(
                look = look,
                index = index,
                selected = isCurrent,
                title = optionDisplayName(option),
                description = optionDescription(option),
                option = option,
                onClick = { if (!isCurrent) onSelect(option) },
            )
            if (option == FeedSourceOption.GITHUB_SEARCH && isCurrent) {
                CuratedGithubOptions(look, config, onGithubOptionsChange)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                stringResource(R.string.feed_sources_reset),
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = if (jewel) pal.secondary else pal.secondary,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onReset)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * One option row. Ink: white plate, a ring that fills black when chosen.
 * Jewel: jewel-tile when selected (hue by index) with a corner blob; unselected
 * rows sit bare on black with a hairline.
 */
@Composable
private fun CuratedFeedOptionRow(
    look: StyleLook,
    index: Int,
    selected: Boolean,
    title: String,
    description: String,
    option: FeedSourceOption,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.tile)
    val content = @Composable { onJewelTile: Boolean ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .border(
                        1.5.dp,
                        if (selected) (if (onJewelTile) Color.White else pal.ink) else pal.tertiary,
                        CircleShape,
                    )
                    .then(
                        if (selected) Modifier.background(if (onJewelTile) Color.White else pal.ink) else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        tint = if (onJewelTile) Color.Black else Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                        fontWeight = if (jewel) FontWeight.Medium else FontWeight.SemiBold,
                        fontSize = if (jewel) 17.sp else 15.sp,
                        color = pal.ink,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 16.sp, color = pal.secondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (jewel) {
        if (selected) {
            val hue = pal.jewelAt(index)
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(hue.copy(alpha = 0.20f), shape)
                        .clickable(onClick = onClick)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                ) { content(true) }
                if (look.blobs.isNotEmpty()) {
                    CornerBlob(
                        style = look.blobAt(index),
                        size = 16.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 10.dp),
                    )
                }
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 4.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { content(false) }
            Hairline(Modifier.fillMaxWidth(), pal.rule)
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .background(Color.White, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content(false) }
    }
}

// ── GitHub Search option panel ────────────────────────────────────────────────

@Composable
private fun CuratedGithubOptions(
    look: StyleLook,
    config: FeedSourceConfig,
    onChange: (String, Int, Int, Boolean) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    var minStars by rememberSaveable(config.sourceId, config.githubMinStars, config.githubMaxStars) {
        mutableStateOf(config.githubMinStars.toString())
    }
    var maxStars by rememberSaveable(config.sourceId, config.githubMinStars, config.githubMaxStars) {
        mutableStateOf(config.githubMaxStars.toString())
    }
    val parsedMin = minStars.toIntOrNull()?.coerceAtLeast(0)
    val parsedMax = maxStars.toIntOrNull()?.coerceAtLeast(0)
    val canApply = parsedMin != null && parsedMax != null && parsedMax >= parsedMin

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 10.dp)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.github_source_options),
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp,
                color = pal.secondary,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "stars" to R.string.github_sort_stars,
                "forks" to R.string.github_sort_forks,
                "updated" to R.string.github_sort_updated,
            ).forEach { (value, label) ->
                val picked = config.githubSort == value
                val bg = when {
                    picked && jewel -> pal.inverted
                    picked -> pal.ink
                    jewel -> Color.Transparent
                    else -> pal.well
                }
                val fg = when {
                    picked && jewel -> pal.onInverted
                    picked -> Color.White
                    else -> pal.ink
                }
                Text(
                    stringResource(label),
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = fg,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(bg)
                        .then(
                            if (jewel && !picked) Modifier.border(1.dp, pal.rule, RoundedCornerShape(999.dp)) else Modifier,
                        )
                        .clickable {
                            onChange(value, config.githubMinStars, config.githubMaxStars, config.githubIncludeArchived)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CuratedFeedNumField(
                look = look,
                value = minStars,
                onValueChange = { minStars = it.filter { ch -> ch.isDigit() } },
                label = stringResource(R.string.github_min_stars),
                modifier = Modifier.weight(1f),
            )
            CuratedFeedNumField(
                look = look,
                value = maxStars,
                onValueChange = { maxStars = it.filter { ch -> ch.isDigit() } },
                label = stringResource(R.string.github_max_stars),
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            CuratedFeedCheckbox(
                look = look,
                checked = config.githubIncludeArchived,
                label = stringResource(R.string.github_include_archived),
                onCheckedChange = { checked ->
                    onChange(
                        config.githubSort,
                        parsedMin ?: config.githubMinStars,
                        parsedMax ?: config.githubMaxStars,
                        checked,
                    )
                },
            )
            Spacer(Modifier.weight(1f))
            val applyBg = when {
                !canApply -> pal.well
                jewel -> pal.inverted
                else -> pal.ink
            }
            val applyFg = when {
                !canApply -> pal.tertiary
                jewel -> pal.onInverted
                else -> Color.White
            }
            Text(
                stringResource(R.string.action_apply),
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = applyFg),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(applyBg)
                    .clickable(enabled = canApply) {
                        onChange(
                            config.githubSort,
                            parsedMin ?: config.githubMinStars,
                            parsedMax ?: config.githubMaxStars,
                            config.githubIncludeArchived,
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun CuratedFeedNumField(
    look: StyleLook,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, color = pal.ink),
        cursorBrush = SolidColor(if (jewel) pal.accent else pal.ink),
        modifier = modifier,
        decorationBox = { inner ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (jewel) pal.plate else Color.White)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 10.sp, color = pal.secondary))
                Spacer(Modifier.height(2.dp))
                inner()
            }
        },
    )
}

@Composable
private fun CuratedFeedCheckbox(
    look: StyleLook,
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .border(1.5.dp, if (checked) (if (jewel) pal.accent else pal.ink) else pal.tertiary, RoundedCornerShape(4.dp))
                .then(
                    if (checked) Modifier.background(if (jewel) pal.accent else pal.ink) else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = if (jewel) Color.Black else Color.White,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary))
    }
}
