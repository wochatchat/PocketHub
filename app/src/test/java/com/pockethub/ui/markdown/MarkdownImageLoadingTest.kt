package com.pockethub.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.disk.DiskCache
import com.pockethub.di.NetworkModule
import com.pockethub.ui.LocalAppImageLoader
import com.pockethub.ui.theme.PocketHubTheme
import com.pockethub.ui.theme.ThemeMode
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class, qualifiers = "w380dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class MarkdownImageLoadingTest {
    // Deliver real IO completions through the UI test clock, as in the display regressions.
    @get:Rule val compose = createComposeRule(kotlinx.coroutines.test.StandardTestDispatcher())
    private val context get() = RuntimeEnvironment.getApplication()

    private fun imageResponse(): MockResponse = MockResponse().addHeader("Content-Type", "image/png")
        .addHeader("Cache-Control", "public, max-age=3600")
        .setBody(Buffer().write(checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/gkd/screenshot-1.png")).use { it.readBytes() }))

    private fun loader(client: OkHttpClient = OkHttpClient()): ImageLoader = NetworkModule.provideImageLoader(context, client).newBuilder()
        // Loopback requests must not depend on Robolectric's simulated connectivity state.
        .networkObserverEnabled(false)
        .diskCache(DiskCache.Builder().directory(File(context.cacheDir, "loading-${System.nanoTime()}"))
            .maxSizeBytes(10L * 1024 * 1024).build()).build()

    private fun show(url: String, loader: ImageLoader) {
        showMarkdown("# READY\n\n| Picture | Notes |\n| --- | --- |\n| ![network-image]($url) | Caption |", loader)
    }

    private var composeView: android.view.View? = null

    private fun showMarkdown(markdown: String, loader: ImageLoader, repo: String = "test/readme", branch: String = "main") {
        compose.setContent {
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect { composeView = view }
            PocketHubTheme(mode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalAppImageLoader provides loader) {
                    Box(Modifier.width(356.dp).then(Modifier.fillMaxSize())
                        .background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
                        MarkdownText(markdown, repoContext = repo, defaultBranch = branch)
                    }
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("READY").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `a slow metadata download does not start a parallel display request`() {
        MockWebServer().use { server ->
            val release = CountDownLatch(1)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    check(release.await(10, TimeUnit.SECONDS))
                    return imageResponse()
                }
            }
            val loader = loader()
            try {
                show(server.url("/slow-image").toString(), loader)
                compose.waitUntil(10_000) { server.requestCount > 0 }
                compose.mainClock.advanceTimeBy(500)
                compose.waitForIdle()
                assertEquals("Display must wait for metadata", 1, server.requestCount)
                assertTrue(compose.onAllNodesWithContentDescription("network-image", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                release.countDown()
                compose.waitUntil(10_000) {
                    compose.waitForIdle()
                    compose.onAllNodesWithContentDescription("network-image", useUnmergedTree = true).fetchSemanticsNodes().size == 1
                }
                assertEquals("Display should reuse the downloaded source", 1, server.requestCount)
            } finally {
                release.countDown()
                loader.shutdown()
            }
        }
    }

    @Test
    fun `a transient image socket timeout recovers before showing an error`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))
            server.enqueue(imageResponse())
            val loader = loader(OkHttpClient.Builder().readTimeout(150, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false).build())
            try {
                show(server.url("/timeout-image").newBuilder().host("127.0.0.1").build().toString(), loader)
                compose.waitUntil(10_000) {
                    compose.waitForIdle()
                    compose.onAllNodesWithContentDescription("network-image", useUnmergedTree = true).fetchSemanticsNodes().size == 1
                }
                assertEquals(2, server.requestCount)
                compose.onNodeWithContentDescription("network-image", useUnmergedTree = true).assertIsDisplayed()
            } finally { loader.shutdown() }
        }
    }

    @Test
    @Config(qualifiers = "w380dp-h1800dp-mdpi")
    fun `original Promise Why and tier diagrams use the real branch URL and cached network source`() {
        val source = checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/omniroute/README.md"))
            .use { it.reader().readText() }.substringAfter("# The Promise").substringBefore("## Available")
        val names = listOf("promise-pillars.svg", "why-pain-fix.svg", "tier-cascade.svg")
        val requests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val decoded = java.util.concurrent.CopyOnWriteArrayList<coil.request.SuccessResult>()
        MockWebServer().use { server ->
            val certificate = okhttp3.tls.HeldCertificate.Builder().commonName("localhost")
                .addSubjectAlternativeName("127.0.0.1").build()
            val serverTls = okhttp3.tls.HandshakeCertificates.Builder().heldCertificate(certificate).build()
            val clientTls = okhttp3.tls.HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
            server.useHttps(serverTls.sslSocketFactory(), false)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    requests += path
                    val name = path.substringAfterLast('/')
                    if (name !in names) return MockResponse().setResponseCode(404)
                    val bytes = checkNotNull(javaClass.getResourceAsStream("/readme/reported-followups/omniroute/$name"))
                        .use { it.readBytes() }
                    return MockResponse().addHeader("Content-Type", "image/svg+xml")
                        .addHeader("Cache-Control", "public, max-age=3600").setBody(Buffer().write(bytes))
                }
            }
            // Keep the original request/cache key; route only the transport into the fixture server.
            val client = OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
                .addInterceptor { chain ->
                    val original = chain.request()
                    assertEquals("raw.githubusercontent.com", original.url.host)
                    val local = server.url(original.url.encodedPath).newBuilder().host("127.0.0.1").build()
                    chain.proceed(original.newBuilder().url(local).build())
                }.build()
            val loader = loader(client).newBuilder().eventListener(object : coil.EventListener {
                override fun onSuccess(request: coil.request.ImageRequest, result: coil.request.SuccessResult) {
                    if (result.drawable is android.graphics.drawable.BitmapDrawable) decoded += result
                }
            }).build()
            try {
                showMarkdown("# READY\n\n# The Promise\n\n$source", loader, "cheaper-inference/OmniRoute", "release/v3.8.56")
                compose.waitUntil(15_000) {
                    compose.waitForIdle()
                    decoded.map { it.request.data }.distinct().size == 3
                }
                assertEquals(names.map { "/cheaper-inference/OmniRoute/release/v3.8.56/docs/diagrams/$it" }.sorted(), requests.sorted())
                assertTrue("Display must reuse the probe source", decoded.all { it.dataSource == coil.decode.DataSource.DISK })
                decoded.forEach {
                    val bitmap = (it.drawable as android.graphics.drawable.BitmapDrawable).bitmap
                    assertTrue(bitmap.width <= 1536 && bitmap.height <= 1536)
                }
                // A completed decode precedes painter state delivery and the first fade-in frame.
                // Pump that frame before advancing the clock and examining the rendered pixels.
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                compose.runOnIdle {
                    val view = checkNotNull(composeView).rootView
                    val frame = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                    try { view.draw(android.graphics.Canvas(frame)) } finally { frame.recycle() }
                }
                compose.mainClock.advanceTimeBy(1_000)
                compose.waitForIdle()
                val images = compose.onAllNodes(
                    hasContentDescription("The Promise", substring = true) or
                        hasContentDescription("Why OmniRoute", substring = true) or
                        hasContentDescription("OmniRoute request flow", substring = true),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes()
                assertEquals(3, images.size)
                images.forEach { assertTrue(it.size.width > 100 && it.size.height > 100) }
                compose.runOnIdle {
                    val view = checkNotNull(composeView).rootView
                    val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                    try {
                        view.draw(android.graphics.Canvas(bitmap))
                        val file = File("build/reports/readme-corpus/screenshots/reported-omniroute-promise-why-network.png")
                        file.parentFile!!.mkdirs()
                        file.outputStream().use { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
                        val origin = IntArray(2).also { checkNotNull(composeView).getLocationInWindow(it) }
                        images.forEachIndexed { index, image ->
                            val bounds = image.boundsInRoot
                            val left = origin[0] + bounds.left.toInt() + 4
                            val top = origin[1] + bounds.top.toInt() + 4
                            val right = origin[0] + bounds.right.toInt() - 4
                            val bottom = origin[1] + bounds.bottom.toInt() - 4
                            assertTrue("${names[index]} must be inside the screenshot", left >= 0 && top >= 0 &&
                                right <= bitmap.width && bottom <= bitmap.height)
                            val colors = HashSet<Int>()
                            var colorful = 0
                            var samples = 0
                            for (y in top until bottom step 2) for (x in left until right step 2) {
                                val color = bitmap.getPixel(x, y)
                                colors += color
                                val channels = listOf(android.graphics.Color.red(color), android.graphics.Color.green(color),
                                    android.graphics.Color.blue(color))
                                if (channels.max() - channels.min() > 25) colorful++
                                samples++
                            }
                            assertTrue("${names[index]} was not painted: ${colors.size} colors", colors.size > 32)
                            assertTrue("${names[index]} has no visible diagram: $colorful/$samples colored pixels",
                                colorful > samples / 20)
                        }
                    } finally { bitmap.recycle() }
                }
            } finally { loader.shutdown() }
        }
    }

    @Test
    fun `a failed table image retries in place and keeps its caption and cell`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(imageResponse())
            val loader = loader()
            try {
                show(server.url("/recoverable-image").toString(), loader)
                compose.waitUntil(10_000) {
                    compose.waitForIdle()
                    compose.onAllNodesWithContentDescription(context.getString(com.pockethub.R.string.action_retry), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(1, server.requestCount)
                compose.onNodeWithText("Caption", useUnmergedTree = true).assertExists()
                compose.onNodeWithText(" · HTTP 404", useUnmergedTree = true).assertExists()
                compose.onNodeWithText(context.getString(com.pockethub.R.string.action_retry), useUnmergedTree = true).performClick()
                compose.waitUntil(10_000) {
                    compose.waitForIdle()
                    compose.onAllNodesWithContentDescription("network-image", useUnmergedTree = true).fetchSemanticsNodes().size == 1
                }
                assertEquals(2, server.requestCount)
                compose.onNodeWithText("Caption", useUnmergedTree = true).assertExists()
                compose.onNodeWithContentDescription("network-image", useUnmergedTree = true).assertIsDisplayed()
            } finally {
                loader.shutdown()
            }
        }
    }
}
