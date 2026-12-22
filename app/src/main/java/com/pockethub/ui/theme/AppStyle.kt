package com.pockethub.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/**
 * PocketHub style variants — each one is a complete visual identity (palette + typography
 * + corner language). Switching restyles every screen, dialog and bottom sheet because
 * they all read from MaterialTheme + these locals.
 */
enum class AppStyle(val key: String) {
    /** Linear-inspired calm dark (the original PocketHub look). */
    LinearDark("linear_dark"),
    /** GitHub Primer-inspired airy light. */
    PrimerLight("primer_light"),
    /** Solarized paper — warm beige, low-glare reading theme. */
    Paper("paper"),
    /** Neon cyber terminal — pure black, electric cyan/magenta. */
    Neon("neon"),
    /** Lavender dream — soft violet pastels, rounded, friendly. */
    Lavender("lavender"),
    /** Forest — deep green botanical, earthy accent. */
    Forest("forest");

    companion object {
        fun fromKey(key: String?): AppStyle = entries.firstOrNull { it.key == key } ?: LinearDark
    }
}

/**
 * Per-style design tokens beyond color/typography.
 *
 * @param cornerScale Multiplier applied to the base corner radii. 0.0 = fully square
 *   (terminal/brutalist), 1.0 = default M3 radii, 2.0 = very round (friendly).
 * @param monoFont    Monospace family used for code/diff viewers.
 * @param displayFont Primary family for headings/body when a style wants a distinct voice;
 *   null = system default.
 */
data class StyleTokens(
    val cornerScale: Float,
    val monoFont: FontFamily,
    val displayFont: FontFamily?,
    /** Accent gradient pair for hero surfaces (headers, FABs) — flat color if equal. */
    val accentA: Color,
    val accentB: Color,
    /**
     * Interaction "feel" owned by the style. Presses are physical springs, not
     * fixed-duration tweens: LinearDark is liquid, Paper is stone-heavy,
     * Lavender is jelly, Neon is a hard terminal click, etc.
     */
    val pressDamping: Float = 0.55f,
    val pressStiffness: Float = 400f,
    /** Entrance/exit durations for page + card choreography. */
    val enterMs: Int = 260,
    val exitMs: Int = 200,
    /** Stagger step between list items (capped by Motion.MAX_STAGGER_MS). */
    val cascadeStepMs: Int = 45,
    /**
     * Strength of the ambient aurora wash behind the home tabs. Light styles
     * keep it low; dark styles can afford a little more color.
     */
    val ambientAlpha: Float = 0.08f,
    /** Glass/hero glow master switch (Paper and Primer stay matte). */
    val allowGlass: Boolean = true,
)

val LocalStyleTokens = compositionLocalOf {
    StyleTokens(
        cornerScale = 1.0f,
        monoFont = FontFamily.Monospace,
        displayFont = null,
        accentA = Color(0xFF7C8BFF),
        accentB = Color(0xFF7C8BFF),
        pressDamping = 0.55f,
        pressStiffness = 400f,
        enterMs = 260,
        exitMs = 200,
        cascadeStepMs = 45,
        ambientAlpha = 0.08f,
        allowGlass = true,
    )
}

/** Currently-active style, for places that need to branch beyond tokens. */
val LocalAppStyle = compositionLocalOf { AppStyle.LinearDark }
