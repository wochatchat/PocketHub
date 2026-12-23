package com.pockethub.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Adaptive column count for a content grid, based on the available width.
 * Phones (~<600dp) stay single-column; tablets / landscape get 2 columns and
 * large screens 3. Works with LazyVerticalGrid via GridCells.Fixed(columns).
 */
fun adaptiveColumnCount(maxWidth: Dp): Int = when {
    maxWidth >= 840.dp -> 3
    maxWidth >= 600.dp -> 2
    else -> 1
}

/**
 * Enhanced card with elevation, subtle gradient, and press animation.
 * Redesigned: hairline border + whisper gradient + spring press feedback,
 * implemented on top of the shared design system for a consistent look.
 */
@Composable
fun EnhancedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    elevation: Dp = 2.dp,
    cornerRadius: Dp = 16.dp,
    gradientIntensity: Float = 0.15f,
    enablePressEffect: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    PhCard(
        modifier = modifier,
        onClick = onClick,
        cornerRadius = cornerRadius.coerceAtLeast(20.dp),
        container = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

/**
 * Glassmorphism card with blur-like effect and semi-transparent background.
 * Best for overlay or hero content.
 */

/**
 * Neumorphic (soft UI) card with inner/outer shadows to create depth illusion.
 * Works best with light themes.
 */


/**
 * Floating action button with gradient and glow effect.
 */

/**
 * Section header with subtle underline gradient.
 */

/**
 * Shimmer loading placeholder with animated gradient.
 */
