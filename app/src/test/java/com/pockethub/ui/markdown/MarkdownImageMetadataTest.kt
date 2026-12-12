package com.pockethub.ui.markdown

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Rule
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MarkdownImageMetadataTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @get:Rule val compose = createComposeRule()

    /** Coil resumes on Android main; keep Robolectric's looper pumping instead of blocking it. */
    private fun runImageTest(block: suspend () -> Unit) {
        val outcome = AtomicReference<Result<Unit>?>(null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            compose.runOnIdle {
                scope.launch { outcome.set(runCatching { block() }) }
            }
            compose.waitUntil(10_000) { outcome.get() != null }
            checkNotNull(outcome.get()).getOrThrow()
        } finally {
            compose.runOnIdle { scope.cancel() }
        }
    }

    private fun fixture(name: String): File = File.createTempFile("readme-image-", ".svg", context.cacheDir).apply {
        writeBytes(checkNotNull(this@MarkdownImageMetadataTest.javaClass.getResourceAsStream("/readme/revanced-manager/$name")).use { it.readBytes() })
    }

    @Test
    fun `real ReVanced headline dimensions are read without allocating its 265 MiB bitmap`() = runImageTest {
        val loader = ImageLoader.Builder(context).components { add(SvgDecoder.Factory()) }.build()
        try {
            val source = fixture("headline-dark.svg")
            val metadata = loader.execute(markdownImageMetadataRequest(context, source.toURI().toString()))
            assertTrue(metadata.toString(), metadata is SuccessResult)
            val drawable = (metadata as SuccessResult).drawable
            assertEquals(9600, drawable.intrinsicWidth)
            assertEquals(7249, drawable.intrinsicHeight)
            assertFalse("Metadata must not contain source pixels", drawable is BitmapDrawable)

            val request = ImageRequest.Builder(context).data(source).size(768, 580).scale(Scale.FIT).build()
            val display = loader.execute(request)
            assertTrue(display.toString(), display is SuccessResult)
            val bitmap = ((display as SuccessResult).drawable as BitmapDrawable).bitmap
            assertTrue(bitmap.width <= 768 && bitmap.height <= 580)
            assertTrue("Display must not reuse metadata or decode the original canvas", bitmap.allocationByteCount <= 768 * 580 * 4)
        } finally {
            loader.shutdown()
        }
    }

    @Test
    fun `raster metadata reads original bounds without retaining bitmap pixels`() = runImageTest {
        val file = File.createTempFile("readme-raster-", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(640, 40, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
        val loader = ImageLoader.Builder(context).build()
        try {
            val result = loader.execute(markdownImageMetadataRequest(context, file.toURI().toString()))
            assertTrue(result.toString(), result is SuccessResult)
            val drawable = (result as SuccessResult).drawable
            assertEquals(640, drawable.intrinsicWidth)
            assertEquals(40, drawable.intrinsicHeight)
            assertFalse(drawable is BitmapDrawable)
        } finally {
            loader.shutdown()
        }
    }

    @Test
    fun `SVG badges retain natural dimensions and malformed sources report load failure`() = runImageTest {
        val source = File.createTempFile("readme-badge-", ".svg", context.cacheDir)
        source.writeText("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"122\" height=\"20\"><rect width=\"122\" height=\"20\"/></svg>")
        val loader = ImageLoader.Builder(context).build()
        try {
            val result = loader.execute(markdownImageMetadataRequest(context, source.toURI().toString())) as SuccessResult
            assertEquals(122, result.drawable.intrinsicWidth)
            assertEquals(20, result.drawable.intrinsicHeight)
            source.writeText("<svg invalid")
            assertFalse(loader.execute(markdownImageMetadataRequest(context, source.toURI().toString())) is SuccessResult)
        } finally {
            loader.shutdown()
        }
    }
}
