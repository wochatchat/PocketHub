package com.pockethub.ui.components

import androidx.compose.ui.geometry.Offset

/** One owner from the first pinch/zoomed drag until every pointer is lifted. */
internal class ImagePreviewGesture {
    var ownsGesture = false
        private set
    var isTap = true
        private set
    var pagerOwnsGesture = false
        private set

    private var startedZoomed = false
    private var touchSlop = 0f
    private var accumulatedPan = Offset.Zero

    fun start(zoomed: Boolean, slop: Float) {
        ownsGesture = false
        isTap = true
        pagerOwnsGesture = false
        startedZoomed = zoomed
        touchSlop = slop
        accumulatedPan = Offset.Zero
    }

    fun panToApply(pointerCount: Int, panChange: Offset): Offset {
        if (pagerOwnsGesture) return Offset.Zero
        if (pointerCount >= 2) {
            ownsGesture = true
            isTap = false
        }
        if (ownsGesture) return panChange

        accumulatedPan += panChange
        val distance = accumulatedPan.getDistance()
        if (distance > touchSlop) {
            isTap = false
            if (startedZoomed) {
                ownsGesture = true
                return accumulatedPan * (1f - touchSlop / distance)
            }
        }
        return Offset.Zero
    }

    fun pagerConsumedMovement() {
        pagerOwnsGesture = true
        ownsGesture = false
        isTap = false
    }
}
