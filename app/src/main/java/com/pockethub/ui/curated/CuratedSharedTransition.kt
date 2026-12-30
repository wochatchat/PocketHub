package com.pockethub.ui.curated

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/**
 * Shared-element plumbing for the curated redesign.
 *
 * The whole curated experience (both Ink & Stone and Jewel Serif Night) is
 * wrapped in one [SharedTransitionScope] at the NavHost root, so a repo row
 * in a list and the repo masthead on the detail screen are the same node
 * travelling between two compositions. Legacy screens never opt in: they do
 * not call [sharedElementFor] and see no change.
 *
 * The scope is exposed through [LocalSharedTransitionScope] because the
 * curated screens sit several composables below the NavHost destination.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * The [AnimatedContentScope] of the current NavHost destination, needed by
 * `Modifier.sharedElement(...)`. Supplied by the navigation layer per
 * destination; null when a curated screen is hosted outside the nav graph
 * (previews, tests) — [sharedElementFor] then degrades to a no-op.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalNavAnimatedContentScope = compositionLocalOf<AnimatedContentScope?> { null }

/**
 * Curated shared-element keys, built from data screens already hold (repo
 * full name, issue number, user login) so the list side and the detail side
 * agree without global state.
 */
object CuratedSharedKeys {
    fun repo(fullName: String): Any = "repo:$fullName"
    fun user(login: String): Any = "user:$login"
    fun issue(owner: String, repo: String, number: Int): Any = "issue:$owner/$repo#$number"
    fun pr(owner: String, repo: String, number: Int): Any = "pr:$owner/$repo#$number"
}

/**
 * Opt-in shared element for curated screens: applies `sharedElement` when a
 * scope is available and returns the modifier untouched otherwise. Callers
 * can therefore add it unconditionally in both curated styles without
 * forcing the rest of the app to know about the transition API.
 *
 * @param key one of [CuratedSharedKeys] — the same key on source + target
 * @param cornerRadius clip rounding while the element is in flight
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElementFor(key: Any?, cornerRadius: Dp): Modifier {
    val scope = LocalSharedTransitionScope.current ?: return this
    val contentScope = LocalNavAnimatedContentScope.current ?: return this
    if (key == null) return this
    val shape = RoundedCornerShape(cornerRadius)
    return with(scope) {
        this@sharedElementFor.sharedElement(
            state = rememberSharedContentState(key),
            animatedVisibilityScope = contentScope,
            boundsTransform = curatedBoundsTransform,
            resizeMode = ResizeMode.ScaleToBounds(),
            clipInOverlayDuringTransition = OverlayClip(shape),
            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
        )
    }
}

/**
 * One tween path for every shared element: the list row should glide into
 * the masthead at the same pace the nav transition uses, no bounce.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
private val curatedBoundsTransform = BoundsTransform { _, _ ->
    tween<androidx.compose.ui.geometry.Rect>(durationMillis = 340, easing = FastOutSlowInEasing)
}
