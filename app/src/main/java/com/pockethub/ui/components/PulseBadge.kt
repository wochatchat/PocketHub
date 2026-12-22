package com.pockethub.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import com.pockethub.ui.theme.LocalReduceMotion
import com.pockethub.ui.theme.PhEasing

/**
 * A status glyph that breathes while a CI run is live. Only the running/queued
 * states pulse; finished conclusions stay still so a long list never turns
 * into a strobe. Honours the system "remove animations" setting.
 */
@Composable
fun PulseBadge(
    text: String,
    color: Color,
    style: TextStyle,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val live = pulsing && !reduceMotion
    val alpha = if (live) {
        val transition = rememberInfiniteTransition(label = "pulse_badge")
        val value by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(820, easing = PhEasing.Gliding),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_badge_alpha",
        )
        value
    } else {
        1f
    }
    Text(
        text = text,
        color = color.copy(alpha = color.alpha * alpha),
        style = style,
        modifier = modifier.graphicsLayer {
            val scale = 0.94f + 0.06f * alpha
            scaleX = scale
            scaleY = scale
        },
    )
}
