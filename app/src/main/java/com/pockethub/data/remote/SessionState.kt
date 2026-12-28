package com.pockethub.data.remote

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for "is the app running without an account".
 *
 * Guest mode = no active account row. ViewModels and screens ask this
 * instead of poking AccountRepository directly, so the decision lives in
 * one place and a signed-in session never takes a guest branch by accident.
 *
 * Nothing here writes to the account table — login/sign-out stay in
 * AccountRepository, and AuthState in AppStartupViewModel remains the
 * navigation authority.
 */
@Singleton
class SessionState @Inject constructor(
    private val accounts: AccountRepository,
) {
    /** True while there is no active account (guest mode). */
    val isGuest: Flow<Boolean> = accounts.activeAccount.map { it == null }

    /** One-shot read for call sites that are already on a coroutine. */
    suspend fun isGuestNow(): Boolean = accounts.getActiveAccount() == null
}
