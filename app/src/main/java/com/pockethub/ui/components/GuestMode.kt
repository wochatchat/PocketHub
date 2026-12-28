package com.pockethub.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * True while the app runs in GUEST MODE (no active account). Provided by
 * PocketHubApp from AuthState; screens read it to hide or gate account-only
 * actions. Defaults to false so previews and tests stay signed-in-looking.
 */
val LocalGuestMode = staticCompositionLocalOf { false }
