package com.pockethub.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ink-drop theme flip (idea A's signature moment, in the lightweight form):
 * when the active [AppStyle] changes, a circle of the new background colour
 * sweeps out from the top-trailing corner and then dissolves, so the palette
 * swap reads as an expanding ink drop instead of a hard snap.
 *
 * Cheap by design: one draw pass per frame for ~450 ms, no extra layers, no
 * blur. With system animations disabled it degrades to the instant switch.
 */
@Composable
fun Modifier.themeInkReveal(styleKey: String): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val spread = remember { Animatable(1f) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(styleKey) {
        if (reduceMotion) return@LaunchedEffect
        // New style composed → replay the drop. Start collapsed, sweep out,
        // then dissolve the overlay to reveal the re-themed content.
        spread.snapTo(0f)
        fade.snapTo(1f)
        launch {
            spread.animateTo(1f, tween(300, easing = PhEasing.Emphasized))
        }
        launch {
            delay(220)
            fade.animateTo(0f, tween(230, easing = PhEasing.Exit))
        }
    }

    val bgColor = MaterialTheme.colorScheme.background
    return this.drawWithContent {
        drawContent()
        val alpha = fade.value
        val spreadT = spread.value
        if (alpha <= 0f) return@drawWithContent
        val maxRadius = size.width.coerceAtLeast(size.height) * 1.25f
        val origin = Offset(size.width * 0.88f, size.height * 0.06f)
        drawCircle(
            color = bgColor.copy(alpha = alpha * 0.96f),
            radius = maxRadius * spreadT,
            center = origin,
        )
    }
}
