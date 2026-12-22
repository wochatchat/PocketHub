package com.pockethub.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.pockethub.ui.theme.LocalReduceMotion
import com.pockethub.ui.theme.LocalStyleTokens

/**
 * Unified pull-to-refresh wrapper used across the app so every refreshable
 * surface shares the same look, feel and loading semantics.
 *
 * Wraps [PullToRefreshBox] and keeps the indicator visible until the caller
 * clears [isRefreshing]. This is important because many screens here do network
 * loads via ViewModel flows that are *not* guarded by a boolean — the indicator
 * is the only way the user knows the pull action was accepted.
 *
 * Aurora accent (方案 A 4.3): while refreshing, a rotating two-tone gradient
 * rim sweeps around the default spinner. Draw-phase only (no layout, no
 * blur); disabled under the system reduce-motion setting and for matte
 * styles (allowGlass = false).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    content: @Composable () -> Unit,
) {
    // Tactile acknowledgment when a pull actually triggers a refresh.
    val hapticView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(isRefreshing) {
        if (isRefreshing) Haptics.confirm(hapticView)
    }
    val tokens = LocalStyleTokens.current
    val reduceMotion = LocalReduceMotion.current
    val accentA = MaterialTheme.colorScheme.primary
    val accentB = MaterialTheme.colorScheme.tertiary

    val sweep = if (isRefreshing && !reduceMotion && tokens.allowGlass) {
        val transition = rememberInfiniteTransition(label = "refresh_sweep")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "refresh_sweep_angle",
        )
        value
    } else null

    // Auto-clear the indicator once refreshing stops, so a lingering true doesn't
    // leave a stuck spinner after the owning screen rotates or re-composes.
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (sweep != null) Modifier.drawSweepRim(sweep, accentA, accentB) else Modifier
            ),
    ) {
        content()
    }
}

/**
 * Rotating gradient rim around the pull-refresh spinner position (top-center
 * of the box, where M3 places the indicator). Two opposite gradient arcs
 * rotate together — liquid light circling the spinner. The rim only draws
 * while [angle] is non-null-driven composition is live, i.e. only while
 * refreshing.
 */
private fun Modifier.drawSweepRim(angle: Float, a: Color, b: Color): Modifier =
    drawWithContent {
        drawContent()
        // Spinner sits ~top-center at the M3 default vertical threshold offset.
        val spinnerRadius = 24.dp.toPx() / 2f
        val center = Offset(size.width / 2f, 32.dp.toPx() + spinnerRadius)
        val rimRadius = spinnerRadius + 4.dp.toPx()
        rotate(angle, pivot = center) {
            val brush = Brush.linearGradient(
                colors = listOf(a, b, a),
                start = Offset(center.x - rimRadius, center.y),
                end = Offset(center.x + rimRadius, center.y),
            )
            drawCircle(
                brush = brush,
                radius = rimRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
                alpha = 0.8f,
            )
        }
    }
