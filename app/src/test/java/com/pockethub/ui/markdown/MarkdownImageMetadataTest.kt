package com.pockethub.ui.markdown

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.createComposeRule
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
        compose.setContent {
            Text("Image metadata test")
            LaunchedEffect(Unit) { outcome.set(runCatching { block() }) }
        }
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            outcome.get() != null
        }
        checkNotNull(outcome.get()).getOrThrow()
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
    fun `original OmniRoute SVGs decode visible colored content with bounded pixels in both themes`() = runImageTest {
        val loader = ImageLoader.Builder(context).components { add(SvgDecoder.Factory()) }.build()
        try {
            for (name in listOf("readme-hero.svg", "readme-lts-rail.svg", "works-zero-config.svg")) {
                val source = File(context.cacheDir, name).apply {
                    writeBytes(checkNotNull(this@MarkdownImageMetadataTest.javaClass.getResourceAsStream("/readme/screenshot-regressions/omniroute/$name")).use { it.readBytes() })
                }
                for (dark in listOf(false, true)) {
                    val result = loader.execute(ImageRequest.Builder(context).data(source).size(720, 420)
                        .scale(Scale.FIT).allowHardware(false).bitmapConfig(Bitmap.Config.ARGB_8888)
                        .setParameter("svg-theme-test", dark).decoderFactory(MarkdownSvgDecoderFactory(dark)).build())
                    assertTrue("$name dark=$dark: $result", result is SuccessResult)
                    val bitmap = ((result as SuccessResult).drawable as BitmapDrawable).bitmap
                    assertTrue(bitmap.width <= 720 && bitmap.height <= 420)
                    val colors = mutableSetOf<Int>()
                    for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) colors += bitmap.getPixel(x, y)
                    assertTrue("$name dark=$dark rendered a flat image: ${colors.size} colors", colors.size > 100)
                    val expected = android.graphics.Color.parseColor(if (dark) "#11120f" else "#f3f1e9")
                    assertEquals("$name background dark=$dark", expected, bitmap.getPixel(bitmap.width / 2, 4))
                    val target = File("build/reports/readme-corpus/screenshots").apply { mkdirs() }.resolve("omniroute-${name.removeSuffix(".svg")}-${if (dark) "dark" else "light"}.png")
                    target.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                }
            }
        } finally {
            loader.shutdown()
        }
    }

    @Test
    fun `all sixteen original OmniRoute diagrams decode in both app themes`() = runImageTest {
        val manifest = checkNotNull(javaClass.getResourceAsStream("/readme/reported-followups/omniroute/images.json"))
            .use { org.json.JSONArray(it.reader().readText()) }
        assertEquals(16, manifest.length())
        val loader = ImageLoader.Builder(context).components { add(SvgDecoder.Factory()) }.build()
        val errors = mutableListOf<String>()
        val report = File("build/reports/readme-corpus").apply { mkdirs() }
        try {
            for (index in 0 until manifest.length()) {
                val name = manifest.getJSONObject(index).getString("file")
                val source = File(context.cacheDir, name.substringAfterLast('/')).apply {
                    writeBytes(checkNotNull(this@MarkdownImageMetadataTest.javaClass.getResourceAsStream("/readme/reported-followups/$name")).use { it.readBytes() })
                }
                for (dark in listOf(false, true)) {
                    val result = loader.execute(ImageRequest.Builder(context).data(source).size(720, 600)
                        .scale(Scale.FIT).allowHardware(false).bitmapConfig(Bitmap.Config.ARGB_8888)
                        .setParameter("svg-theme-test", dark).decoderFactory(MarkdownSvgDecoderFactory(dark)).build())
                    if (result !is SuccessResult) {
                        errors += "$name dark=$dark: ${(result as? coil.request.ErrorResult)?.throwable?.stackTraceToString()}"
                        continue
                    }
                    val bitmap = (result.drawable as BitmapDrawable).bitmap
                    assertTrue("$name dimensions", bitmap.width in 1..720 && bitmap.height in 1..600)
                    val colors = mutableSetOf<Int>()
                    for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) colors += bitmap.getPixel(x, y)
                    assertTrue("$name dark=$dark visible content: ${colors.size}", colors.size > 60)
                    assertTrue("$name dark=$dark theme palette", colors.contains(android.graphics.Color.parseColor(if (dark) "#11120f" else "#f3f1e9")))
                    val target = File(report, "screenshots").apply { mkdirs() }.resolve("all-${source.nameWithoutExtension}-${if (dark) "dark" else "light"}.png")
                    target.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                }
            }
        } finally {
            File(report, "all-omniroute-decode-errors.txt").writeText(errors.joinToString("\n"))
            loader.shutdown()
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test
    fun `network metadata and display share one cached source including extensionless redirects`() = runImageTest {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            val data = checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/gkd/screenshot-1.png")).use { it.readBytes() }
            server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(302).addHeader("Location", "/cdn/image"))
            server.enqueue(okhttp3.mockwebserver.MockResponse().addHeader("Content-Type", "image/png")
                .addHeader("Cache-Control", "public, max-age=3600").setBody(okio.Buffer().write(data)))
            val cache = coil.disk.DiskCache.Builder().directory(File(context.cacheDir, "network-metadata-${System.nanoTime()}"))
                .maxSizeBytes(10L * 1024 * 1024).build()
            val loader = ImageLoader.Builder(context).networkObserverEnabled(false).diskCache(cache).build()
            try {
                val url = server.url("/original-without-extension").toString()
                val metadata = loader.execute(markdownImageMetadataRequest(context, url))
                assertTrue((metadata as? coil.request.ErrorResult)?.throwable?.stackTraceToString() ?: metadata.toString(), metadata is SuccessResult)
                assertTrue((metadata as SuccessResult).drawable.intrinsicWidth > 0)
                val display = loader.execute(ImageRequest.Builder(context).data(url).size(120, 240).build())
                assertTrue(display.toString(), display is SuccessResult)
                assertTrue((display as SuccessResult).drawable is BitmapDrawable)
                assertEquals(coil.decode.DataSource.DISK, display.dataSource)
                assertEquals("Probe and display should share the source and its redirect", 2, server.requestCount)
            } finally {
                loader.shutdown()
            }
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
