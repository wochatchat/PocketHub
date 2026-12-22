package com.pockethub.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.pockethub.ui.theme.LocalReduceMotion
import com.pockethub.ui.theme.LocalSemanticColors
import com.pockethub.ui.theme.LocalStyleTokens
import com.pockethub.ui.theme.PhEasing

/**
 * Ambient aurora wash behind the home shell. Two large radial lights are
 * recoloured with the style palette — one follows the active tab, the other
 * is the theme's second accent. It is a pure draw pass (no blur, no extra
 * layer) so the expensive glass look stays optional and cheap.
 *
 * Colour changes use the [PhEasing.Gliding] curve so switching tabs feels like
 * the room slowly changing light instead of a hard palette swap.
 */
@Composable
fun AuroraBackdrop(
    accentA: Color,
    accentB: Color,
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val reduceMotion = LocalReduceMotion.current
    val tokens = LocalStyleTokens.current
    val spec: AnimationSpec<Color> =
        if (reduceMotion) snap() else tween<Color>(620, easing = PhEasing.Gliding)
    val a by animateColorAsState(accentA, spec, label = "aurora_a")
    val b by animateColorAsState(accentB, spec, label = "aurora_b")
    val alphaA = ((tokens.ambientAlpha + 0.07f) * intensity).coerceIn(0f, 0.32f)
    val alphaB = ((tokens.ambientAlpha + 0.04f) * intensity).coerceIn(0f, 0.26f)
    val sheen = if (tokens.allowGlass) 0.022f * intensity else 0f

    Box(
        modifier.drawBehind {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawBehind

            // Cool light, top-left — this is the tab-coloured one.
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(a.copy(alpha = alphaA), a.copy(alpha = 0f)),
                    center = Offset(w * 0.16f, -h * 0.02f),
                    radius = maxOf(w, h) * 0.78f,
                ),
            )
            // Warm counter-light, lower-right — the palette's second accent.
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(b.copy(alpha = alphaB), b.copy(alpha = 0f)),
                    center = Offset(w * 0.96f, h * 0.62f),
                    radius = w * 0.88f,
                ),
            )
            // A whisper of top light so cards read as lit from above.
            if (sheen > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = sheen), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.42f,
                    ),
                )
            }
        },
    )
}

/**
 * Home-shell mapping: explore = primary accent, repos = secondary accent,
 * profile = tertiary. Colours always come from tokens/theme, never hardcoded
 * hex values, so all six styles stay coherent.
 */
@Composable
fun HomeAuroraBackdrop(tabIndex: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val semantic = LocalSemanticColors.current
    val (a, b) = when (tabIndex) {
        0 -> tokens.accentA to scheme.tertiary
        1 -> scheme.secondary to tokens.accentB
        else -> scheme.tertiary to semantic.success
    }
    AuroraBackdrop(
        accentA = a,
        accentB = b,
        modifier = modifier,
        intensity = if (tokens.allowGlass) 1f else 0.65f,
    )
}
