package com.pockethub.ui.markdown

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.request.CachePolicy
import coil.request.ImageRequest
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import kotlinx.coroutines.runInterruptible
import kotlin.math.roundToInt

/** Only the SVG root is needed; paths and embedded resources do not participate in sizing. */
private fun readSvgSize(input: InputStream): Pair<Float, Float> {
    val parser = Xml.newPullParser().apply { setInput(input, null) }
    while (parser.eventType != XmlPullParser.START_TAG && parser.eventType != XmlPullParser.END_DOCUMENT) {
        parser.next()
    }
    if (parser.name != "svg") return -1f to -1f
    val viewBox = parser.getAttributeValue(null, "viewBox")?.trim()?.split(Regex("[\\s,]+"))
        ?.map { it.toFloatOrNull() }
    if (viewBox?.size == 4) {
        val w = viewBox[2]
        val h = viewBox[3]
        if (w != null && h != null && w.isFinite() && h.isFinite() && w > 0f && h > 0f) return w to h
    }
    fun dimension(name: String): Float = parser.getAttributeValue(null, name)?.trim()
        ?.removeSuffix("px")?.toFloatOrNull() ?: -1f
    return dimension("width") to dimension("height")
}

/** Read source dimensions without allocating the source image's pixels (including SVG viewBox). */
internal fun markdownImageMetadataRequest(context: Context, src: String, refresh: Boolean = false): ImageRequest =
    ImageRequest.Builder(context)
        .data(src)
        .diskCachePolicy(if (refresh) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
        // Metadata drawables must never replace, or be mistaken for, rendered images in memory.
        // Keep the disk cache enabled so the display request can reuse the downloaded source.
        .memoryCachePolicy(CachePolicy.DISABLED)
        .decoderFactory { result, _, _ ->
            Decoder {
                runInterruptible {
                    val source = result.source.source()
                    val prefix = source.peek().use {
                        it.request(1024)
                        it.readUtf8(minOf(it.buffer.size, 1024L))
                    }
                    val (width, height) = if (result.mimeType == "image/svg+xml" ||
                        prefix.contains("<svg", ignoreCase = true)
                    ) {
                        readSvgSize(source.inputStream())
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeStream(source.inputStream(), null, bounds)
                        bounds.outWidth.toFloat() to bounds.outHeight.toFloat()
                    }
                    fun dimension(value: Float): Int =
                        if (value.isFinite() && value > 0f) value.roundToInt().coerceAtLeast(1) else -1
                    val w = dimension(width)
                    val h = dimension(height)
                    DecodeResult(
                        drawable = object : ColorDrawable(Color.TRANSPARENT) {
                            override fun getIntrinsicWidth() = w
                            override fun getIntrinsicHeight() = h
                        },
                        isSampled = false,
                    )
                }
            }
        }
        .build()

/** Bound both decode axes, even when a surrounding Column has infinite height. */
internal fun markdownImageDecodeSize(widthDp: Float, heightDp: Float, density: Float): IntSize {
    val display = fitMarkdownImage(widthDp, heightDp, 360f, 420f)
    val pixels = fitMarkdownImage(display.width * density, display.height * density, 1536f, 1536f)
    return IntSize(pixels.width.roundToInt().coerceAtLeast(1), pixels.height.roundToInt().coerceAtLeast(1))
}

@Composable
internal fun rememberMarkdownImageRequest(src: String, widthDp: Float, heightDp: Float): ImageRequest {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val dark = com.pockethub.ui.theme.LocalDarkTheme.current
    return remember(context, src, widthDp, heightDp, density, dark) {
        val size = markdownImageDecodeSize(widthDp, heightDp, density)
        ImageRequest.Builder(context)
            .data(src)
            .size(size.width, size.height)
            .scale(coil.size.Scale.FIT)
            .precision(coil.size.Precision.EXACT)
            .setParameter("pockethub#svg-theme-v1", dark)
            .decoderFactory(MarkdownSvgDecoderFactory(dark))
            .build()
    }
}
