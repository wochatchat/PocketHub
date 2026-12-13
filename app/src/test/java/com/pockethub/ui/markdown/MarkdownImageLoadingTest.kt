package com.pockethub.ui.markdown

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
@OptIn(ExperimentalTestApi::class)
class MarkdownImageLoadingTest {
    @get:Rule val compose = createComposeRule(kotlinx.coroutines.test.StandardTestDispatcher())
    private val context get() = RuntimeEnvironment.getApplication()

    private fun imageResponse(): MockResponse = MockResponse().addHeader("Content-Type", "image/png")
        .addHeader("Cache-Control", "public, max-age=3600")
        .setBody(Buffer().write(checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/gkd/screenshot-1.png")).use { it.readBytes() }))

    private fun loader(): ImageLoader = NetworkModule.provideImageLoader(context, OkHttpClient()).newBuilder()
        // Loopback requests must not depend on Robolectric's simulated connectivity state.
        .networkObserverEnabled(false)
        .diskCache(DiskCache.Builder().directory(File(context.cacheDir, "loading-${System.nanoTime()}"))
            .maxSizeBytes(10L * 1024 * 1024).build()).build()

    private fun show(url: String, loader: ImageLoader) {
        compose.setContent {
            PocketHubTheme(mode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalAppImageLoader provides loader) {
                    Box(Modifier.width(356.dp)) {
                        MarkdownText("# READY\n\n| Picture | Notes |\n| --- | --- |\n| ![network-image]($url) | Caption |")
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
