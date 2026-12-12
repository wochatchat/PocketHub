package com.pockethub.ui.markdown

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import com.pockethub.ui.LocalAppImageLoader
import com.pockethub.ui.theme.PocketHubTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Actual MarkdownText -> Compose layout, beyond the parser/token snapshots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MarkdownDisplayTest {
    @get:Rule val compose = createComposeRule()
    private var composeView: android.view.View? = null

    private fun show(markdown: String, onLink: (String, LinkKind) -> Unit = { _, _ -> }) {
        val loader = ImageLoader.Builder(RuntimeEnvironment.getApplication()).build()
        compose.setContent {
            val view = LocalView.current
            SideEffect { composeView = view }
            PocketHubTheme {
                CompositionLocalProvider(LocalAppImageLoader provides loader) {
                    Box(Modifier.width(380.dp).fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp)) {
                        MarkdownText(markdown, repoContext = "test/readme", defaultBranch = "main", onLinkClick = onLink)
                    }
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("READY", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun screenshot(name: String) {
        val target = File("build/reports/readme-corpus/screenshots").apply { mkdirs() }.resolve("$name.png")
        compose.runOnIdle {
            val view = checkNotNull(composeView) { "Compose view missing for $name" }.rootView
            check(view.width > 0 && view.height > 0) { "Compose view was not measured for $name" }
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(android.graphics.Canvas(bitmap))
                target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun `nested quoted tables alerts and tasks are visible in actual layout`() {
        show("""
            # READY

            > ## 引用标题
            >
            > | 平台 | 状态 |
            > | --- | ---: |
            > | Android | 支持 |
            >
            > - [x] 已完成
            >
            > > [!NOTE]
            > > 深层提示保留
        """.trimIndent())
        listOf("引用标题", "平台", "状态", "Android", "支持", "已完成", "☑ ", "Note", "深层提示保留").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        val bullet = compose.onNodeWithText("☑ ", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val item = compose.onNodeWithText("已完成", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("Task marker must align with the first text line", item.top, bullet.top, 1f)
        screenshot("nested-quote-table-task-alert")
    }

    @Test
    fun `code stays literal and balanced links navigate to the complete URL`() {
        val links = mutableListOf<String>()
        show("""
            # READY

            `<b>字面</b> &amp; ![img](./code.png)`

            `` a `多反引号` b ``

            [文档](https://example.com/a_(b))

            &#x1F680; &#128512; &amp;lt;
        """.trimIndent()) { url, _ -> links += url }
        compose.onNodeWithText("<b>字面</b> &amp; ![img](./code.png)", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("a `多反引号` b", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("🚀 😀 &lt;", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("文档", useUnmergedTree = true).performTouchInput { click(center) }
        assertEquals(listOf("https://example.com/a_(b)"), links)
        screenshot("literal-code-unicode-link")
    }

    @Test
    fun `HTML code and later paragraphs stay correct after a longer closing fence`() {
        show("# READY\n\n````html\n<b>字面</b>\n``````\n\n<p>后续正文</p>\n\n" +
            "<p>before <code>&lt;b&gt;x&lt;/b&gt; &amp;copy;</code> after</p>\n\n`` tail ` value ``")
        compose.onNodeWithText("<b>字面</b>", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("后续正文", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("before <b>x</b> &copy; after", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("tail ` value", useUnmergedTree = true).assertExists()
        screenshot("longer-fence-html-code-entities")
    }

    @Test
    fun `centered html and uneven table cells keep layout content`() {
        show("""
            # READY

            <div align="center">

            居中文字

            </div>

            <p>第一段</p><p>第二段</p>

            Left | Right
            --- | ---:
            short |
            one | two | ignored
        """.trimIndent())
        listOf("居中文字", "第一段", "第二段", "Left", "Right", "short", "one", "two").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        compose.onNodeWithText("ignored", useUnmergedTree = true).assertDoesNotExist()
        screenshot("centered-html-ragged-table")
    }
}
