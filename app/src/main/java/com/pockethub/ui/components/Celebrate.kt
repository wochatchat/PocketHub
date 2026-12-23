package com.pockethub.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.pockethub.ui.theme.PhEasing
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Small confetti burst that plays once when [trigger] increments. Colours come
 * from the active spectrum; the whole show is capped at ~700ms and 12 pieces so
 * it never competes with scrolling.
 */
@Composable
fun CelebrationBurst(
    trigger: Int,
    modifier: Modifier = Modifier,
    colors: List<Color>,
) {
    var lastTrigger by remember { mutableIntStateOf(trigger) }
    val progress = remember { Animatable(1f) }
    val pieces = remember {
        List(12) { i ->
            val angle = (i / 12f) * 6.283f + Random.nextFloat() * 0.4f
            val speed = 0.55f + Random.nextFloat() * 0.6f
            Triple(angle, speed, 0.35f + Random.nextFloat() * 0.4f)
        }
    }
    LaunchedEffect(trigger) {
        if (trigger != lastTrigger) {
            lastTrigger = trigger
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(720, easing = PhEasing.Emphasized))
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val radius = size.minDimension * 0.42f
        pieces.forEachIndexed { index, (angle, speed, sizeFactor) ->
            val distance = radius * p * speed
            val x = size.width / 2 + cos(angle) * distance
            val y = size.height / 2 + sin(angle) * distance + p * p * radius * 0.5f
            val alpha = (1f - p).coerceIn(0f, 1f)
            rotate(degrees = p * 420f * (if (index % 2 == 0) 1f else -1f), pivot = Offset(x, y)) {
                drawRect(
                    color = colors[index % colors.size].copy(alpha = alpha),
                    topLeft = Offset(x - 3f, y - 6f * sizeFactor),
                    size = androidx.compose.ui.geometry.Size(6f, 12f * sizeFactor),
                )
            }
        }
    }
}
