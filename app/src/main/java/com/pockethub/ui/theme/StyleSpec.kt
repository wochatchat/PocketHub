package com.pockethub.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The curated style system for PocketHub's second redesign.
 *
 * Instead of re-theming Material per screen, each style owns a small, explicit
 * contract ([StyleSpec]). Screens ask the spec for their own vocabulary —
 * plates, the one inverted block, disc glyphs, jewel tiles — so the two styles
 * share code without sharing looks.
 *
 *  - [StyleSpec.InkStone]        — Ink & Stone (light, monochrome notebook).
 *  - [StyleSpec.JewelSerifNight] — Jewel Serif Night (dark, jewel-gallery).
 */
sealed class StyleSpec(val key: String, val isDark: Boolean) {

    data object InkStone : StyleSpec("ink_stone", isDark = false)

    data object JewelSerifNight : StyleSpec("jewel_serif_night", isDark = true)

    companion object {
        val entries: List<StyleSpec> = listOf(InkStone, JewelSerifNight)

        fun fromKey(key: String?): StyleSpec? = entries.firstOrNull { it.key == key }
    }
}

// ── Attribute records read by screens ─────────────────────────────────────────

enum class BlobShape { Circle, Clover, Leaf, Droplet, Square }

/** A corner blob (Jewel) that marks a tile's kind. */
@Immutable
data class BlobStyle(val color: Color, val shape: BlobShape)

@Immutable
data class StylePalette(
    /** Page background. */
    val canvas: Color,
    /** Borderless plates / tiles that sit on the canvas. */
    val plate: Color,
    /** Inset wells, block drawings, tab selection. */
    val well: Color,
    /** The one inverted block per screen (Ink: black block; Jewel: white pill). */
    val inverted: Color,
    val onInverted: Color,
    /** Secondary type on inverted blocks. */
    val onInvertedSecondary: Color,
    val ink: Color,
    val secondary: Color,
    val tertiary: Color,
    /** Hairline rule. */
    val rule: Color,
    /** Jewel only — the five jewel hues that colour tiles. */
    val jewels: List<Color>,
    /** Ink only — the single slate-blue allowed on chart lines / selection rings. */
    val accent: Color,
)

@Immutable
data class StyleShape(
    val hero: Dp,
    val tile: Dp,
    val plate: Dp,
    val pill: Dp,
    val disc: Dp,
    val iconButton: Dp,
    val tabItem: Dp,
)

@Immutable
data class StyleMetrics(
    val margin: Dp,
    val platePadding: Dp,
    val gridGap: Dp,
    val sectionGap: Dp,
    /** Space reserved under a tab screen so the floating capsule never covers content. */
    val bottomInset: Dp,
    val tabHeight: Dp,
    val navBarMargin: Dp,
)

/** The attribute record a screen reads from [LocalStyleSpecs]. */
@Immutable
data class StyleLook(
    val spec: StyleSpec,
    val palette: StylePalette,
    val shape: StyleShape,
    val metrics: StyleMetrics,
    /** Corner blob per jewel hue — same order as [StylePalette.jewels]. */
    val blobs: List<BlobStyle>,
    /** Text-reveal stagger per item (Jewel only; Ink reveals in a single beat). */
    val staggerMs: Int,
)

/** Attribute record for a curated style (property access is the intended read). */
val StyleSpec.look: StyleLook get() = when (this) {
    StyleSpec.InkStone -> inkLook
    StyleSpec.JewelSerifNight -> jewelLook
}

private val inkLook = StyleLook(
    spec = StyleSpec.InkStone,
    palette = StylePalette(
        canvas = Color(0xFFF1F2F4),
        plate = Color(0xFFFFFFFF),
        well = Color(0xFFE3E4E6),
        inverted = Color(0xFF111111),
        onInverted = Color(0xFFFFFFFF),
        onInvertedSecondary = Color(0xFFA7ABB0),
        ink = Color(0xFF111111),
        secondary = Color(0xFF5F6368),
        tertiary = Color(0xFFA7ABB0),
        rule = Color(0xFFE3E4E6),
        jewels = emptyList(),
        accent = Color(0xFF8FA9C4),
    ),
    shape = StyleShape(
        hero = 20.dp, tile = 20.dp, plate = 24.dp, pill = 9999.dp,
        disc = 24.dp, iconButton = 40.dp, tabItem = 9999.dp,
    ),
    metrics = StyleMetrics(
        margin = 16.dp, platePadding = 16.dp, gridGap = 12.dp, sectionGap = 16.dp,
        bottomInset = 104.dp, tabHeight = 56.dp, navBarMargin = 0.dp,
    ),
    blobs = emptyList(),
    staggerMs = 0,
)

private val jewelLook = StyleLook(
    spec = StyleSpec.JewelSerifNight,
    palette = StylePalette(
        canvas = Color(0xFF000000),
        plate = Color(0xFF1F1F1F),
        well = Color(0xFF2C2C2C),
        inverted = Color(0xFFFFFFFF),
        onInverted = Color(0xFF000000),
        onInvertedSecondary = Color(0xFF5F6368),
        ink = Color(0xFFFFFFFF),
        secondary = Color(0xFFB9B6AF),
        tertiary = Color(0xFF6E6B66),
        rule = Color(0xFF2C2C2C),
        jewels = listOf(
            Color(0xFF7EC8BE), // teal
            Color(0xFFF8D858), // yellow
            Color(0xFF5B8DEF), // blue
            Color(0xFFFF6B5B), // coral
            Color(0xFFB48CF2), // violet
        ),
        accent = Color(0xFF7EC8BE),
    ),
    shape = StyleShape(
        hero = 30.dp, tile = 24.dp, plate = 26.dp, pill = 9999.dp,
        disc = 28.dp, iconButton = 40.dp, tabItem = 9999.dp,
    ),
    metrics = StyleMetrics(
        margin = 20.dp, platePadding = 20.dp, gridGap = 12.dp, sectionGap = 28.dp,
        bottomInset = 104.dp, tabHeight = 56.dp, navBarMargin = 18.dp,
    ),
    blobs = listOf(
        BlobStyle(Color(0xFF7EC8BE), BlobShape.Clover),
        BlobStyle(Color(0xFFF8D858), BlobShape.Circle),
        BlobStyle(Color(0xFF5B8DEF), BlobShape.Leaf),
        BlobStyle(Color(0xFFFF6B5B), BlobShape.Droplet),
        BlobStyle(Color(0xFFB48CF2), BlobShape.Square),
    ),
    staggerMs = 38,
)

// ── Style-parametric vocabulary ───────────────────────────────────────────────

/**
 * The single press-feedback wrapper used across both styles.
 *
 * Ink & Stone: scale 0.97, opacity 0.85 on the press-in spring.
 * Jewel Serif Night: scale 0.982 "settle" on the tile-lift spring.
 * `shape` clips the touch surface; the caller keeps its own padding so tap
 * targets stay generous.
 */
@Composable
fun Modifier.phPressable(
    shape: Shape,
    interactionSource: MutableInteractionSource,
    spec: StyleSpec,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val ink = spec is StyleSpec.InkStone
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) if (ink) 0.97f else 0.982f else 1f,
        animationSpec = if (ink) Motion.PressIn else Motion.Lift,
        label = "ph_press_scale",
    )
    return this
        .clip(shape)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (pressed && enabled && ink) 0.85f else 1f
        }
}

/**
 * Corner blob (Jewel) — the flat, solid-colour organic mark pinned to a tile's
 * top-right corner. It overhangs the tile edge like the reference gallery cards.
 * Ink ignores blobs (it uses disc glyphs instead).
 */
@Composable
fun CornerBlob(
    style: BlobStyle,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val shape: Shape = when (style.shape) {
        BlobShape.Circle -> CircleShape
        BlobShape.Clover -> RoundedCornerShape(22.dp)
        BlobShape.Leaf -> RoundedCornerShape(topStart = 22.dp, topEnd = 5.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        BlobShape.Droplet -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 5.dp)
        BlobShape.Square -> RoundedCornerShape(8.dp)
    }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(style.color),
    )
}

/**
 * A filled glyph inside a disc.
 *
 * Ink & Stone: black disc with a solid white glyph. Jewel: flat colour disc —
 * used sparingly for legend marks.
 */
@Composable
fun GlyphDisc(
    disc: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = disc,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** Shorthand for the style's padded page content. */
fun StyleMetrics.contentPadding(extraBottom: Dp = 0.dp): PaddingValues =
    PaddingValues(
        start = margin,
        end = margin,
        top = 12.dp,
        bottom = bottomInset + extraBottom,
    )

enum class StatusKind { Success, Danger, Warning, Info }

/** Semantic colour for a status dot in either style. Ink stays monochrome. */
@Composable
fun statusInk(spec: StyleSpec, kind: StatusKind): Color = when (spec) {
    StyleSpec.InkStone -> Color(0xFF111111)
    StyleSpec.JewelSerifNight -> when (kind) {
        StatusKind.Success -> Color(0xFF7EC8BE)
        StatusKind.Danger -> Color(0xFFFF6B5B)
        StatusKind.Warning -> Color(0xFFF8D858)
        StatusKind.Info -> Color(0xFF5B8DEF)
    }
}

/** Hairline rule used between fact rows inside a plate. */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color) {
    Box(
        modifier
            .height(0.5.dp)
            .background(color),
    )
}

/** Animated colour alias so state changes ease instead of snapping. */
@Composable
fun animatedInk(target: Color, spec: StyleSpec): Color =
    animateColorAsState(
        targetValue = target,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (spec is StyleSpec.InkStone) 180 else 220,
        ),
        label = "ph_color",
    ).value

// ── Safe palette access ───────────────────────────────────────────────────────
//
// [StylePalette.jewels] is intentionally empty under Ink & Stone, so any
// `jewels[index % jewels.size]` without a prior emptiness guard throws
// ArithmeticException / IndexOutOfBoundsException on the very first frame.
// Always go through [jewelAt] instead of indexing the list directly.

/** Jewel hue at [index], or [fallback] (Ink: `pal.well`) when the style has none. */
fun StylePalette.jewelAt(index: Int, fallback: Color = well): Color =
    if (jewels.isEmpty()) fallback else jewels[((index % jewels.size) + jewels.size) % jewels.size]

/**
 * Corner blob at [index]. Styles without blobs (Ink) get a zero-alpha blob so
 * callers can stay non-nullable and draw nothing visible instead of crashing.
 */
fun StyleLook.blobAt(index: Int): BlobStyle =
    if (blobs.isEmpty()) BlobStyle(Color.Transparent, BlobShape.Circle)
    else blobs[((index % blobs.size) + blobs.size) % blobs.size]
