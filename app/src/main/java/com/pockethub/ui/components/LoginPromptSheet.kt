package com.pockethub.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pockethub.R

/** What the guest tried to do — drives the copy in [LoginPromptSheet]. */
enum class LoginReason {
    STAR, WATCH, FORK, FOLLOW, COMMENT, REACTION, REVIEW, NEW_ISSUE, CODE_SEARCH, NOTIFICATIONS, MY_REPOS, RATE_LIMIT,
}

/** Asks the host to show the login prompt for [reason]. Provided by PocketHubApp. */
val LocalLoginPrompter = staticCompositionLocalOf<(LoginReason) -> Unit> { {} }

/**
 * Guest gate for an action: runs [action] when signed in, otherwise raises
 * the login prompt for [reason]. Wrap the onClick of any write action with
 * this instead of threading a callback through every screen signature.
 */
@Composable
fun rememberGuestGuard(): (LoginReason, () -> Unit) -> Unit {
    val isGuest = LocalGuestMode.current
    val prompt = LocalLoginPrompter.current
    return remember(isGuest, prompt) { { reason, action -> if (isGuest) prompt(reason) else action() } }
}

/**
 * Bottom sheet explaining that the action needs an account, with one
 * primary step: sign in. Pure UI — the host owns navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginPromptSheet(
    reason: LoginReason,
    onLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = com.pockethub.ui.theme.currentStyleLook()?.let { com.pockethub.ui.curated.curatedSheetColor(it) } ?: ModalBottomSheetDefaults.ContainerColor,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(stringResource(reason.titleRes()), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.guest_prompt_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.guest_gate_action))
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.guest_prompt_dismiss))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** State holder so a screen can host one [LoginPromptSheet] with a few lines. */
class LoginPromptState {
    var reason by mutableStateOf<LoginReason?>(null)
        private set

    fun show(r: LoginReason) { reason = r }
    fun dismiss() { reason = null }
}

@Composable
fun rememberLoginPromptState(): LoginPromptState = remember { LoginPromptState() }

/**
 * Replaces the comment input box in guest mode: a single tappable row that
 * raises the login prompt instead of offering a text field that can't post.
 */
@Composable
fun GuestCommentHint(modifier: Modifier = Modifier) {
    val prompt = LocalLoginPrompter.current
    TextButton(
        onClick = { prompt(LoginReason.COMMENT) },
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(stringResource(R.string.guest_reason_comment), color = MaterialTheme.colorScheme.primary)
    }
}

private fun LoginReason.titleRes(): Int = when (this) {
    LoginReason.STAR -> R.string.guest_reason_star
    LoginReason.WATCH -> R.string.guest_reason_watch
    LoginReason.FORK -> R.string.guest_reason_fork
    LoginReason.FOLLOW -> R.string.guest_reason_follow
    LoginReason.COMMENT -> R.string.guest_reason_comment
    LoginReason.REACTION -> R.string.guest_reason_reaction
    LoginReason.REVIEW -> R.string.guest_reason_review
    LoginReason.NEW_ISSUE -> R.string.guest_reason_new_issue
    LoginReason.CODE_SEARCH -> R.string.guest_reason_code_search
    LoginReason.NOTIFICATIONS -> R.string.guest_reason_notifications
    LoginReason.MY_REPOS -> R.string.guest_reason_my_repos
    LoginReason.RATE_LIMIT -> R.string.guest_reason_rate_limit
}
