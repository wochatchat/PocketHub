package com.pockethub.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.compositionLocalOf

/**
 * PocketHub's motion language ("Spectrum").
 *
 * Every curve here is deliberately expressive: entrances decelerate hard,
 * exits accelerate away, and playful moments use a small overshoot. Compose
 * springs drive anything the finger touches so the UI never waits for a
 * fixed duration to feel alive.
 */
object PhEasing {
    /** Fast-out / long soft landing — the default entrance curve. */
    val Emphasized = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1f)
    /** Gentle acceleration away — exits and dismissals. */
    val Exit = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
    /** Small overshoot for toggles, badges and celebratory moments. */
    val Overshoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    /** Symmetric drift for shimmer, rotation and ambient motion. */
    val Glide = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    /** A tighter overshoot for the pill tabs / segmented controls. */
    val Springy = CubicBezierEasing(0.22f, 1.2f, 0.36f, 1f)
}

/** True while the OS "remove animations" setting is on. */
val LocalReduceMotion = compositionLocalOf { false }

/** Spring used for interactive surfaces. */
fun phPressSpring(
    damping: Float = 0.6f,
    stiffness: Float = 520f,
) = spring<Float>(dampingRatio = damping, stiffness = stiffness)

/** Standard entrance tween; 120ms fade is used when motion is reduced. */
fun phEnterMillis(millis: Int = 420, reduced: Boolean = false): Int =
    if (reduced) 120 else millis

/** Exit tween duration. */
fun phExitMillis(millis: Int = 240, reduced: Boolean = false): Int =
    if (reduced) 90 else millis

/** Typed helper so call sites stay readable. */
fun <T> phEnterTween(
    millis: Int = 420,
    delayMillis: Int = 0,
    reduced: Boolean = false,
) = tween<T>(
    durationMillis = phEnterMillis(millis, reduced),
    delayMillis = if (reduced) 0 else delayMillis,
    easing = if (reduced) PhEasing.Exit else PhEasing.Emphasized,
)
