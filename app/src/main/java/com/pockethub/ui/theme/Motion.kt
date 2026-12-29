package com.pockethub.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset

/**
 * Motion vocabulary for the curated styles. Every spring here is lifted from a
 * stringers.io reference implementation that integrates its springs by hand
 * (`v += (-k * (x - target) - c * v) * dt`, k = 1/response², c = 2·damping/response)
 * and re-expressed in Compose's (response, dampingFraction) terms — Compose uses
 * the same second-order system, so response = period and damping = ζ map 1:1.
 *
 * Keep this file the single source of motion constants. Screen-level code should
 * name the intent ([Motion.press], [Motion.reveal], …) instead of inventing
 * local stiffness numbers.
 */
object Motion {

    /** Response (s) → stiffness for Compose's default 1.0 mass: k = (2π/response)². */
    private fun stiffnessOf(response: Float): Float {
        val w = (2.0 * Math.PI / response).toFloat()
        return w * w
    }

    private fun <T> tuned(response: Float, damping: Float): SpringSpec<T> =
        spring(dampingRatio = damping, stiffness = stiffnessOf(response))

    // ── Ink & Stone ──────────────────────────────────────────────────────────
    /** Press-in on plates/tiles — spring(g, 0.25, 0.68) from the reference card set. */
    val PressIn: SpringSpec<Float> = tuned(0.25f, 0.68f)
    /** Release / pop-back — spring(g, 0.42, 0.68) (elastic-quantity-stepper). */
    val Release: SpringSpec<Float> = tuned(0.42f, 0.68f)
    /** Layout morph between grid and list — grid-to-list-layout-morph presets. */
    val Morph: SpringSpec<Float> = tuned(0.44f, 0.78f)
    val MorphKick: SpringSpec<Float> = tuned(0.95f, 0.66f)
    /** Scrollbar / indicator / selection ring snap — morphing-search-filter-pill (0.32, 0.74). */
    val Selection: SpringSpec<Float> = tuned(0.32f, 0.74f)

    // ── Jewel Serif Night ────────────────────────────────────────────────────
    /** Star micro-pop — spring-star-rating-micro-pop: w=19, ζ=0.36 → response≈0.33. */
    val Pop: SpringSpec<Float> = tuned(0.33f, 0.36f)
    /** Squash under the pop — w=26, ζ=0.34. */
    val Squash: SpringSpec<Float> = tuned(0.24f, 0.34f)
    /** Tile lift (card expand) — shared-element-card-expand (0.42, 0.72). */
    val Lift: SpringSpec<Float> = tuned(0.42f, 0.72f)
    /** Corner blob float / overshoot — dynamic-pill-toast (0.5, 0.52). */
    val Blob: SpringSpec<Float> = tuned(0.5f, 0.52f)
    /** Pill morph (tab capsule) — morphing-search-filter-pill letters (0.30, 0.72). */
    val Capsule: SpringSpec<Float> = tuned(0.30f, 0.72f)

    /** [Capsule] at Dp precision (the tab indicator slides on Dp values). */
    val CapsuleDp: SpringSpec<androidx.compose.ui.unit.Dp> = tuned(0.30f, 0.72f)

    /** Integer-position sibling of [Selection] for offset animations. */
    val OffsetSnap: SpringSpec<IntOffset> = tuned(0.34f, 0.78f)
    /** Integer-position sibling of [Pop]. */
    val OffsetPop: SpringSpec<IntOffset> = tuned(0.33f, 0.42f)

    /** Damped spring for vertical reveal of list rows (staggered). */
    val Reveal: SpringSpec<Float> = tuned(0.36f, 0.82f)

    /** Standard fade-out used before a route swap. */
    const val FAST_FADE_MS = 140
}
