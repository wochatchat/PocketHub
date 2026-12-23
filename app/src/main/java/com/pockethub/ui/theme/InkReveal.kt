package com.pockethub.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

/**
 * Circular "ink drop" theme reveal: when [trigger] changes, an expanding circle
 * clipped from [origin] sweeps the old screen away. The overlay paints the new
 * background colour while a radial highlight rims the wavefront.
 */
@Composable
fun InkReveal(
    trigger: Any?,
    color: Color,
    origin: Offset,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(1f) }
    var lastTrigger by remember { mutableStateOf(trigger) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) {
        if (!settled) {
            // The first value is just the persisted preference arriving.
            settled = true
            lastTrigger = trigger
            return@LaunchedEffect
        }
        if (trigger != lastTrigger) {
            lastTrigger = trigger
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(620, easing = PhEasing.Emphasized))
        }
    }
    Box(modifier.fillMaxSize().clipToBounds().drawWithContent {
        drawContent()
        if (progress.value < 1f) {
            val maxRadius = kotlin.math.hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
            val radius = maxRadius * progress.value
            // Scrim fades away as the ripple expands, so the new theme is
            // revealed from the origin outward without an inverted wipe.
            drawRect(color.copy(alpha = 0.92f * (1f - progress.value)))
            drawCircle(
                color = Color.White.copy(alpha = 0.30f * (1f - progress.value)),
                radius = radius,
                center = origin,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f),
            )
        }
    }) { content() }
}
