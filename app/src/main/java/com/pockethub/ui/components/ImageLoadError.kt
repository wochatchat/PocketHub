package com.pockethub.ui.components

import android.content.Context
import coil.network.HttpException
import com.pockethub.R
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** A short, actionable failure reason shared by inline images and their preview. */
internal fun imageLoadError(context: Context, error: Throwable?): String {
    var cause = error
    repeat(8) {
        when (val current = cause) {
            null -> return context.getString(R.string.image_load_failed)
            is HttpException -> return context.getString(R.string.image_load_http, current.response.code)
            is InterruptedIOException -> return context.getString(R.string.image_load_timeout)
            is UnknownHostException -> return context.getString(R.string.image_load_dns)
            is ConnectException -> return context.getString(R.string.image_load_connection)
            is SSLException -> return context.getString(R.string.image_load_tls)
            else -> cause = current.cause
        }
    }
    return context.getString(R.string.image_load_failed)
}
