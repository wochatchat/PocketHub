package com.pockethub.util

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads only the first [maxChars] characters of a response body.
 *
 * Raw repository files can be much larger than the preview/highlighting limit.
 * Reading the whole body first wastes memory and can trigger an avoidable OOM;
 * callers only need the prefix that the viewer can render.
 */
suspend fun OkHttpClient.getCappedText(request: Request, maxChars: Int = 1_000_000): String? =
    suspendCancellableCoroutine<String?> { continuation ->
        val call = newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isCancelled) return
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val text = try {
                    response.use {
                        if (continuation.isCancelled) return
                        if (it.isSuccessful) it.readCappedText(maxChars) else null
                    }
                } catch (e: Exception) {
                    // Body reads happen on OkHttp's callback thread. Propagate
                    // a broken stream to the caller instead of crashing it.
                    if (!continuation.isCancelled) continuation.resumeWithException(e)
                    return
                }
                if (!continuation.isCancelled) continuation.resume(text)
            }
        })
    }

fun Response.readCappedText(maxChars: Int = 1_000_000): String? {
    val responseBody = body ?: return null
    responseBody.charStream().use { reader ->
        val result = StringBuilder(minOf(maxChars, 16 * 1024))
        val buffer = CharArray(16 * 1024)
        while (result.length < maxChars) {
            val count = reader.read(buffer, 0, minOf(buffer.size, maxChars - result.length))
            if (count < 0) break
            result.append(buffer, 0, count)
        }
        return result.toString()
    }
}
