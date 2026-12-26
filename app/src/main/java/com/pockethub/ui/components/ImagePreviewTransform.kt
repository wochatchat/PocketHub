package com.pockethub.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.min

internal data class ImageTransform(
    val scale: Float = 1f,
    val offset: Offset = Offset.Zero,
)

/** All gesture and animation writes share one live, atomic transform. */
@Stable
internal class ImagePreviewState {
    var transform by mutableStateOf(ImageTransform())
        private set

    private var container = IntSize.Zero
    private var image = IntSize.Zero
    private var animation: Job? = null

    val isZoomed: Boolean get() = transform.scale > 1f

    fun updateContainer(size: IntSize) {
        if (container == size) return
        stopAnimation()
        container = size
        clampOffset()
    }

    fun updateImage(size: IntSize) {
        if (image == size) return
        stopAnimation()
        image = size
        clampOffset()
    }

    fun clearImage() {
        stopAnimation()
        image = IntSize.Zero
        transform = ImageTransform()
    }

    fun stopAnimation() {
        animation?.cancel()
        animation = null
    }

    fun animateTo(scope: CoroutineScope, targetScale: Float) {
        stopAnimation()
        val start = transform
        animation = scope.launch {
            animate(0f, 1f, animationSpec = tween(180)) { fraction, _ ->
                val scale = start.scale + (targetScale - start.scale) * fraction
                transform = ImageTransform(
                    scale = scale,
                    offset = panImage(start.offset * (1f - fraction), Offset.Zero, container, image, scale),
                )
            }
        }
    }

    fun applyTransform(zoomChange: Float, previousCentroid: Offset, panChange: Offset) {
        transform = transformImage(
            currentScale = transform.scale,
            currentOffset = transform.offset,
            zoomChange = zoomChange,
            previousCentroid = previousCentroid,
            panChange = panChange,
            container = container,
            image = image,
        )
    }

    fun finishGesture() {
        if (transform.scale <= 1.02f) transform = ImageTransform()
    }

    fun pan(delta: Offset) {
        transform = transform.copy(
            offset = panImage(transform.offset, delta, container, image, transform.scale),
        )
    }

    private fun clampOffset() = pan(Offset.Zero)
}

/** Translation limits for a ContentScale.Fit image at [scale]. */
internal fun imagePanBounds(
    container: IntSize,
    image: IntSize,
    scale: Float,
): Offset {
    if (container.width <= 0 || container.height <= 0 || image.width <= 0 || image.height <= 0) {
        return Offset.Zero
    }
    val fitScale = min(
        container.width.toFloat() / image.width,
        container.height.toFloat() / image.height,
    )
    val displayedWidth = image.width * fitScale
    val displayedHeight = image.height * fitScale
    return Offset(
        x = ((displayedWidth * scale - container.width) / 2f).coerceAtLeast(0f),
        y = ((displayedHeight * scale - container.height) / 2f).coerceAtLeast(0f),
    )
}

/** Applies pinch zoom, centroid movement, and two-finger pan as one transform. */
internal fun transformImage(
    currentScale: Float,
    currentOffset: Offset,
    zoomChange: Float,
    previousCentroid: Offset,
    panChange: Offset,
    container: IntSize,
    image: IntSize,
): ImageTransform {
    val nextScale = (currentScale * zoomChange).coerceIn(1f, 6f)
    val appliedZoom = nextScale / currentScale
    val center = Offset(container.width / 2f, container.height / 2f)
    val focus = previousCentroid - center
    val transformedOffset = Offset(
        x = (currentOffset.x - focus.x) * appliedZoom + focus.x + panChange.x,
        y = (currentOffset.y - focus.y) * appliedZoom + focus.y + panChange.y,
    )
    val bounds = imagePanBounds(container, image, nextScale)
    return ImageTransform(
        scale = nextScale,
        offset = Offset(
            x = transformedOffset.x.coerceIn(-bounds.x, bounds.x),
            y = transformedOffset.y.coerceIn(-bounds.y, bounds.y),
        ),
    )
}

internal fun panImage(
    offset: Offset,
    delta: Offset,
    container: IntSize,
    image: IntSize,
    scale: Float,
): Offset {
    val bounds = imagePanBounds(container, image, scale)
    return Offset(
        x = (offset.x + delta.x).coerceIn(-bounds.x, bounds.x),
        y = (offset.y + delta.y).coerceIn(-bounds.y, bounds.y),
    )
}
