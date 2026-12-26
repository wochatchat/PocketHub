package com.pockethub.di

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** Public image traffic uses the app DNS and redirects without API credentials. */
internal fun imageHttpClient(publicClient: OkHttpClient): OkHttpClient = publicClient.newBuilder()
    .callTimeout(35, TimeUnit.SECONDS)
    .addInterceptor(ImageRetryInterceptor())
    .build()

/** One bounded retry for temporary transport/server failures; permanent HTTP failures stay visible. */
internal class ImageRetryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = try {
            chain.proceed(request)
        } catch (error: IOException) {
            // Socket timeouts are temporary IO failures, not coroutine/thread cancellation.
            // The call timeout still bounds both attempts, including slow connections.
            if (chain.call().isCanceled() || Thread.currentThread().isInterrupted ||
                (error is InterruptedIOException && error !is SocketTimeoutException) ||
                error is ProtocolException || error is SSLException
            ) throw error
            return chain.proceed(request)
        }
        if (response.code !in setOf(500, 502, 503, 504) || response.header("Retry-After") != null || chain.call().isCanceled()) return response
        response.close()
        return chain.proceed(request)
    }
}
