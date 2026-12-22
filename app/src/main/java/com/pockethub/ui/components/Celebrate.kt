package com.pockethub.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pockethub.ui.theme.LocalReduceMotion
import com.pockethub.ui.theme.PhEasing
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Particle(val angleDeg: Float, val distanceFactor: Float, val delayMs: Int, val sizeFactor: Float)

private val BurstParticles: List<Particle> = List(10) { i ->
    val rng = Random(7)
    Particle(
        angleDeg = i * 36f + rng.nextFloat() * 14f,
        distanceFactor = 0.55f + rng.nextFloat() * 0.45f,
        delayMs = i * 25,
        sizeFactor = 0.6f + rng.nextFloat() * 0.4f,
    )
}

/**
 * Celebration particle burst around a composable's content. Fires once each
 * time [trigger] increments; the wrapped content stays interactive throughout.
 *
 * Performance red lines from the motion spec: ≤ 12 particles, total life
 * ≤ 800 ms, draw-phase only (no layout properties touched per frame),
 * disabled entirely when the system "remove animations" setting is on.
 *
 * Composable modifier factory — same pattern as [pressScale]; the Animatable
 * values are Compose state read inside the draw scope, so only the draw
 * phase re-runs while the burst plays.
 */
@Composable
fun Modifier.particleBurst(
    trigger: Int,
    color: Color,
    radius: Dp = 22.dp,
): Modifier {
    val progress = remember { List(10) { Animatable(0f) } }
    LaunchedEffect(trigger) {
        if (trigger <= 0) return@LaunchedEffect
        BurstParticles.forEachIndexed { i, p ->
            progress[i].snapTo(0f)
            launch {
                delay(p.delayMs.toLong())
                progress[i].animateTo(1f, tween(520, easing = PhEasing.Exit))
            }
        }
    }
    if (LocalReduceMotion.current) return this
    val densityPx = androidx.compose.ui.platform.LocalDensity.current.density
    return this.drawWithContent {
        drawContent()
        BurstParticles.forEachIndexed { i, p ->
            val t = progress[i].value
            if (t <= 0f || t >= 1f) return@forEachIndexed
            val angleRad = Math.toRadians(p.angleDeg.toDouble())
            val dist = radius.toPx() * p.distanceFactor * (0.5f + t * 1.6f)
            val cx = center.x + cos(angleRad).toFloat() * dist
            val cy = center.y + sin(angleRad).toFloat() * dist
            drawCircle(
                color = color.copy(alpha = (1f - t) * 0.9f),
                radius = 2.6f * p.sizeFactor * densityPx / 2f,
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * Rolling number: when [value] changes the digits count up instead of
 * snapping. Callers pass a tabular/monospace style when they need strict
 * width stability; the spring settle keeps the motion tactile either way.
 */
@Composable
fun RollingNumber(
    value: Long,
    modifier: Modifier = Modifier,
    style: TextStyle,
    color: Color,
) {
    val reduceMotion = LocalReduceMotion.current
    val animated by animateFloatAsState(
        targetValue = value.toFloat(),
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.9f,
            stiffness = 300f,
        ),
        label = "rolling_number",
    )
    Text(
        text = animated.toLong().toString(),
        style = style,
        color = color,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}
