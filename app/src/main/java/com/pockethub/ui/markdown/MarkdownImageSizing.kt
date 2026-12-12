package com.pockethub.ui.markdown

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.min
import kotlin.math.roundToInt

/** Shrink both axes together; independent width/height clamps distort the image's layout box. */
internal fun fitMarkdownImage(width: Float, height: Float, maxWidth: Float, maxHeight: Float): Size {
    val w = width.takeIf { it.isFinite() && it > 0f } ?: 96f
    val h = height.takeIf { it.isFinite() && it > 0f } ?: 20f
    val scale = min(1f, min(maxWidth.coerceAtLeast(0f) / w, maxHeight.coerceAtLeast(0f) / h))
    return Size(w * scale, h * scale)
}

/** The host may be a narrow table cell or quote; fit again using its actual available width. */
internal fun Modifier.markdownImageBounds(widthDp: Float, heightDp: Float): Modifier = layout { measurable, constraints ->
    val desired = fitMarkdownImage(widthDp, heightDp, 360f, 420f)
    val fitted = fitMarkdownImage(
        desired.width * density, desired.height * density,
        constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(),
    )
    val width = fitted.width.roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
    val height = fitted.height.roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { placeable.placeRelative(0, 0) }
}
