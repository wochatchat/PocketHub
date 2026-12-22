package com.pockethub.ui.theme

import android.animation.ValueAnimator
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * The PocketHub curve family. One vocabulary for the whole app so screens,
 * cards, sheets and overlays all decelerate the same way (idea D from the
 * motion redesign, combined with the aurora material of idea A).
 *
 *  - [Emphasized] fast start, long soft landing — entrances and tab changes
 *  - [Exit]       gentle acceleration — dismissals, old-page fade
 *  - [Overshoot]  a small lick past the target — celebrate/commit moments
 *  - [Gliding]    constant-feeling drift — shimmer, aurora, progress
 */
object PhEasing {
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Exit: Easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
    val Overshoot: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val Gliding: Easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
}

/**
 * System "remove animations" (animator scale 0, transition scale 0, or the
 * accessibility toggle on newer Android versions). Provided once by
 * [PocketHubTheme]; components read it to collapse motion to a short fade.
 */
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    var reduce by remember(context) { mutableStateOf(readReduceMotion(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduce = readReduceMotion(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(ANIMATOR_DURATION_SCALE), false, observer,
        )
        resolver.registerContentObserver(
            Settings.Global.getUriFor(TRANSITION_ANIMATION_SCALE), false, observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduce
}

private const val ANIMATOR_DURATION_SCALE = "animator_duration_scale"
private const val TRANSITION_ANIMATION_SCALE = "transition_animation_scale"

private fun readReduceMotion(context: Context): Boolean {
    val resolver = context.contentResolver
    val animatorScale = Settings.Global.getFloat(resolver, ANIMATOR_DURATION_SCALE, 1f)
    val transitionScale = Settings.Global.getFloat(resolver, TRANSITION_ANIMATION_SCALE, 1f)
    return !ValueAnimator.areAnimatorsEnabled() || animatorScale == 0f || transitionScale == 0f
}
