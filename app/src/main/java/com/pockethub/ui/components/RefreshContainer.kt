package com.pockethub.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.pockethub.ui.theme.LocalDarkTheme
import com.pockethub.ui.theme.LocalReduceMotion

/**
 * Unified pull-to-refresh wrapper. Keeps the established behaviour (indicator
 * stays until the owner clears [isRefreshing]) but paints a Spectrum halo ring
 * behind the default indicator: an iridescent sweep that spins while loading.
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
    val hapticView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) Haptics.confirm(hapticView)
    }
    val stops = spectrumStops()
    val dark = LocalDarkTheme.current
    val reduced = LocalReduceMotion.current
    val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "refresh_spin")
    val angle = spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                1100,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "refresh_angle",
    )

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                // A soft halo at the top while refreshing — visible behind the
                // pill indicator, never blocking touch.
                if (isRefreshing && !reduced) {
                    val ringRadius = 26.dp.toPx()
                    val center = Offset(size.width / 2f, 58.dp.toPx())
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(stops[0], stops[1], stops[2], stops[0]),
                            center = center,
                        ),
                        radius = ringRadius,
                        center = center,
                        alpha = if (dark) 0.55f else 0.4f,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                    rotate(angle.value, pivot = center) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.65f),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx()),
                            // Partial arc via sweep gradient would need PathEffect;
                            // full ring with rotation reads as a shimmering orbit.
                        )
                    }
                }
            },
    ) {
        content()
    }
}
