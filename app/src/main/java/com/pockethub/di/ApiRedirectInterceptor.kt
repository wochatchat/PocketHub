package com.pockethub.di

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Follows same-origin GET/HEAD redirects only. The GitHub API answers a renamed
 * repository with 301 Location: https://api.github.com/repositories/<id>/...,
 * which otherwise surfaced as a generic load error.
 *
 * Cross-origin redirects (workflow job logs → signed blob storage) are left to
 * the caller so the Authorization header is never forwarded off-origin.
 */
class ApiRedirectInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var response = chain.proceed(request)
        var current = request
        var hops = 0
        while (hops < MAX_HOPS && current.method in REDIRECTED_METHODS && response.isRedirect()) {
            val target = response.header("Location")?.let(current.url::resolve) ?: break
            if (!target.sameOrigin(request.url)) break
            response.close()
            current = current.newBuilder().url(target).build()
            response = chain.proceed(current)
            hops++
        }
        return response
    }

    private fun Response.isRedirect(): Boolean = code == 301 || code == 302 || code == 307 || code == 308

    private fun HttpUrl.sameOrigin(other: HttpUrl): Boolean =
        scheme == other.scheme && host == other.host && port == other.port

    companion object {
        private const val MAX_HOPS = 3
        private val REDIRECTED_METHODS = setOf("GET", "HEAD")
    }
}
