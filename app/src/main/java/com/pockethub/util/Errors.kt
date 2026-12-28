package com.pockethub.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pockethub.R
import com.pockethub.ui.components.LocalGuestMode
import retrofit2.HttpException

/**
 * 用户可读的错误消息，统一优先级：
 * GitHub API 响应体的 `message` 字段（如 "Not Found"、校验失败原因）
 * > "HTTP <code>" > 本地 localizedMessage > [fallback]。
 *
 * 背景：Retrofit 的 HttpException.localizedMessage 只有 "HTTP 404 "，
 * 会丢掉 GitHub 返回的具体原因，这里统一解析恢复。
 */
fun Throwable.userMessage(fallback: String = "Something went wrong"): String {
    if (this is HttpException) {
        val apiMsg = runCatching { response()?.errorBody()?.string() }.getOrNull()
            ?.let { body -> Regex("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(body)?.groupValues?.getOrNull(1) }
        // A 5xx from our own infra (Cloudflare 1101 etc.) has no GitHub-style
        // JSON body; the bare "HTTP 500" tells the user nothing — defer to the
        // caller's actionable fallback instead.
        if (code() >= 500) return fallback
        if (!apiMsg.isNullOrBlank()) return apiMsg
        return "HTTP ${code()}"
    }
    return localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
}

/** True for GitHub's anonymous rate-limit response: 403 with the limit exhausted. */
fun Throwable.isRateLimited(): Boolean {
    if (this !is HttpException || code() != 403) return false
    val remaining = runCatching { response()?.headers()?.get("X-RateLimit-Remaining") }.getOrNull()
    if (remaining == "0") return true
    val body = runCatching { response()?.errorBody()?.string() }.getOrNull().orEmpty()
    return "API rate limit exceeded" in body
}

/** True for a 404 — anonymous users get 404 (not 403) for private repos. */
fun Throwable.isNotFound(): Boolean = this is HttpException && code() == 404

/**
 * Error copy for the guest session. Signed-in callers never need this: the
 * anonymous-only failure modes are mapped to actionable text that says "sign
 * in", everything else falls through to [userMessage].
 */
@Composable
fun guestErrorMessage(e: Throwable, fallback: String): String =
    if (LocalGuestMode.current && e.isRateLimited()) stringResource(R.string.guest_rate_limit_body) else e.userMessage(fallback)

/** Text-only variant for states that already flattened the exception to a message. */
/** Marker a ViewModel can emit when an anonymous 404 may be a private repo. */
const val GUEST_PRIVATE_REPO_MARKER = "--guest-private-repo--"

@Composable
fun guestErrorMessage(message: String, fallback: String): String {
    if (!LocalGuestMode.current) return message
    return when {
        "rate limit" in message.lowercase() -> stringResource(R.string.guest_rate_limit_body)
        message == GUEST_PRIVATE_REPO_MARKER -> stringResource(R.string.guest_private_hint)
        else -> message
    }
}
