package com.pockethub.ui.markdown

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import coil.decode.SvgDecoder
import coil.map.Mapper
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.EventListener
import android.net.Uri
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertTrue
import com.pockethub.ui.LocalAppImageLoader
import com.pockethub.ui.theme.PocketHubTheme
import com.pockethub.ui.theme.ThemeMode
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
@OptIn(ExperimentalTestApi::class)
class MarkdownDisplayTest {
    // Queue real IO completions until Compose pumps its clock on the UI thread.
    @get:Rule val compose = createComposeRule(kotlinx.coroutines.test.StandardTestDispatcher())
    private var composeView: android.view.View? = null

    private fun show(
        markdown: String,
        loader: ImageLoader = ImageLoader.Builder(RuntimeEnvironment.getApplication()).build(),
        mode: ThemeMode = ThemeMode.Dark,
        repo: String = "test/readme",
        branch: String = "main",
        onLink: (String, LinkKind) -> Unit = { _, _ -> },
    ) {
        compose.setContent {
            val view = LocalView.current
            SideEffect { composeView = view }
            PocketHubTheme(mode = mode) {
                CompositionLocalProvider(LocalAppImageLoader provides loader) {
                    Box(Modifier.width(380.dp).fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp).verticalScroll(rememberScrollState())) {
                        MarkdownText(markdown, repoContext = repo, defaultBranch = branch, onLinkClick = onLink)
                    }
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("READY", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun fixtureLoader(onSuccess: (SuccessResult) -> Unit = {}): ImageLoader {
        val context = RuntimeEnvironment.getApplication()
        val manifest = checkNotNull(javaClass.getResourceAsStream("/readme/revanced-manager/images.json"))
            .use { org.json.JSONArray(it.reader().readText()) }
        val sources = (0 until manifest.length()).associate { index ->
            val asset = manifest.getJSONObject(index)
            val name = asset.getString("file")
            val target = File(context.cacheDir, name)
            target.writeBytes(checkNotNull(javaClass.getResourceAsStream("/readme/revanced-manager/$name")).use { it.readBytes() })
            asset.getString("src") to Uri.fromFile(target)
        }
        return ImageLoader.Builder(context).eventListener(object : EventListener {
            override fun onSuccess(request: ImageRequest, result: SuccessResult) = onSuccess(result)
        }).components {
            add(SvgDecoder.Factory())
            add(Mapper<String, Uri> { data, _ ->
                sources[data] ?: sources.entries.firstOrNull { (src, _) -> data.endsWith(src) }?.value
                    ?: sources.getValue(when {
                        data.contains("headline") && data.contains("dark") -> "assets/revanced-headline/revanced-headline-vertical-dark.svg"
                        data.contains("headline") -> "assets/revanced-headline/revanced-headline-vertical-light.svg"
                        else -> "assets/revanced-logo/revanced-logo.svg"
                    })
            })
        }.build()
    }

    @Test
    @Config(qualifiers = "w380dp-h1600dp-notnight-mdpi")
    fun `real ReVanced README lays out with bounded headline and 24dp social icons`() {
        val source = checkNotNull(javaClass.getResourceAsStream("/readme/revanced-manager/README.md")).use { it.reader().readText() }
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        show(source + "\n\nREADY", fixtureLoader { decoded += it })
        try {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasContentDescription("picture"), useUnmergedTree = true).fetchSemanticsNodes().size == 8 &&
                    decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.map { it.request.data }.distinct().size == 10
            }
        } finally {
            screenshot("revanced-readme-real-svg")
            compose.onRoot(useUnmergedTree = true).printToLog("ReVancedLayout")
        }
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val images = compose.onAllNodes(hasContentDescription("picture"), useUnmergedTree = true).fetchSemanticsNodes()
        val headline = images.first().size
        assertEquals(256f * density, headline.width.toFloat(), 1f)
        assertEquals(256f * 7249f / 9600f * density, headline.height.toFloat(), 1f)
        images.drop(1).forEachIndexed { index, image ->
            assertEquals("Social icon $index: ${image.size}", 24f * density, image.size.height.toFloat(), 1f)
        }
        assertTrue(images.all { it.size.width <= 360f * density && it.size.height <= 420f * density })
        val iconBounds = images.drop(1).map { it.boundsInRoot }
        assertTrue("Social icons should share one row: $iconBounds", iconBounds.all {
            kotlin.math.abs(it.top - iconBounds.first().top) <= 1f
        })
        val rowCenter = (iconBounds.first().left + iconBounds.last().right) / 2f
        assertEquals("Social icon row should stay centered", images.first().boundsInRoot.center.x, rowCenter, 2f)
        assertTrue("Explicit break must separate headline and icons", iconBounds.first().top >= images.first().boundsInRoot.bottom)
        val headlineRequests = decoded.filter { it.request.data.toString().contains("headline") }
        assertTrue("App dark theme must select the dark SVG even with a light system", headlineRequests.all {
            it.request.data.toString().contains("headline-vertical-dark.svg")
        })
        compose.onNodeWithText("💊 ReVanced Manager", useUnmergedTree = true).assertExists()
        screenshot("revanced-readme-real-svg")
    }

    @Test
    @Config(qualifiers = "w380dp-h800dp-night-mdpi")
    fun `light app theme selects the light SVG when the system is dark`() {
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        val source = "# READY\n\n<picture>" +
            "<source media=\"(prefers-color-scheme: dark)\" srcset=\"assets/revanced-headline/revanced-headline-vertical-dark.svg\">" +
            "<source media=\"(prefers-color-scheme: light)\" srcset=\"assets/revanced-headline/revanced-headline-vertical-light.svg\">" +
            "<img alt=\"theme-logo\" width=\"120\" src=\"assets/revanced-headline/revanced-headline-vertical-dark.svg\"></picture>"
        show(source, fixtureLoader { decoded += it }, mode = ThemeMode.Light)
        try {
            compose.waitUntil(10_000) {
                compose.waitForIdle()
                decoded.any { it.drawable is android.graphics.drawable.BitmapDrawable } &&
                    compose.onAllNodesWithContentDescription("theme-logo", useUnmergedTree = true).fetchSemanticsNodes().size == 1
            }
            assertTrue(decoded.toString(), decoded.all { it.request.data.toString().endsWith("headline-vertical-light.svg") })
        } finally {
            screenshot("light-app-dark-system-picture")
        }
    }

    @Test
    fun `quoted SVG and narrow table cells fit without intrinsic subcomposition queries`() {
        show("# READY\n\n> <img src=\"https://example.com/logo.svg\" alt=\"quote-logo\" width=\"240\" height=\"120\">\n\n" +
            "| A | B | C |\n| --- | --- | --- |\n" +
            "| <img src=\"https://example.com/a.svg\" alt=\"cell-logo\" width=\"240\" height=\"120\"> | b | c |", fixtureLoader())
        try {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasContentDescription("quote-logo"), useUnmergedTree = true).fetchSemanticsNodes().size == 1 &&
                    compose.onAllNodes(hasContentDescription("cell-logo"), useUnmergedTree = true).fetchSemanticsNodes().size == 1
            }
        } finally {
            screenshot("quoted-image-narrow-table")
            compose.onRoot(useUnmergedTree = true).printToLog("QuotedImageLayout")
        }
        val quote = compose.onNodeWithContentDescription("quote-logo", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val cell = compose.onNodeWithContentDescription("cell-logo", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(2f, quote.width / quote.height, 0.03f)
        assertEquals(2f, cell.width / cell.height, 0.03f)
        assertTrue("Cell image must fit the narrow column", cell.width <= 130f)
        screenshot("quoted-image-narrow-table")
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

    private fun screenshotSource(repo: String): String = checkNotNull(javaClass.getResourceAsStream(
        "/readme/screenshot-regressions/$repo/README.md",
    )).use { it.reader().readText() }

    private fun screenshotLoader(onError: (coil.request.ErrorResult) -> Unit = {}, onSuccess: (SuccessResult) -> Unit = {}): ImageLoader {
        val context = RuntimeEnvironment.getApplication()
        val manifest = checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/images.json"))
            .use { org.json.JSONArray(it.reader().readText()) }
        val sources = (0 until manifest.length()).associate { index ->
            val asset = manifest.getJSONObject(index)
            val file = asset.getString("file")
            val target = File(context.cacheDir, "screenshot-${file.replace('/', '-')}")
            target.writeBytes(checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/$file")).use { it.readBytes() })
            asset.getString("src") to Uri.fromFile(target)
        }
        return ImageLoader.Builder(context).eventListener(object : EventListener {
            override fun onSuccess(request: ImageRequest, result: SuccessResult) = onSuccess(result)
            override fun onError(request: ImageRequest, result: coil.request.ErrorResult) = onError(result)
        }).components {
            add(SvgDecoder.Factory())
            add(Mapper<String, Uri> { data, _ ->
                sources[data] ?: sources.entries.firstOrNull { (src, _) ->
                    !src.startsWith("https://") && data.endsWith("/$src")
                }?.value ?: Uri.fromFile(File(context.cacheDir, "missing-original-image"))
            })
        }.build()
    }

    @Test
    @Config(qualifiers = "w380dp-h1400dp-notnight-mdpi")
    fun `reported Orca keycap links show icons next to tappable labels`() {
        val source = screenshotSource("orca").substringAfter("## Supported Agents").substringBefore("\n## ")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        val links = mutableListOf<String>()
        show("# Supported Agents READY\n\n$source", screenshotLoader { decoded += it }) { url, _ -> links += url }
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            decoded.any { it.drawable is android.graphics.drawable.BitmapDrawable }
        }
        val image = compose.onNodeWithContentDescription("Claude Code logo", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val label = compose.onNode(hasText("Claude Code", substring = true), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Icon $image should sit next to label $label", kotlin.math.abs(image.center.y - label.center.y) < 12f && image.right <= label.left)
        compose.onNode(hasText("Claude Code", substring = true), useUnmergedTree = true).performTouchInput { click(center) }
        assertEquals("https://docs.anthropic.com/claude/docs/claude-code", links.single())
        assertTrue(compose.onAllNodes(hasText("<img", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        screenshot("reported-orca-agent-links")
    }

    @Test
    @Config(qualifiers = "w380dp-h1800dp-notnight-mdpi")
    fun `reported VoiceStudio hero renders normal links and badge instead of code`() {
        val source = screenshotSource("voicestudio").substringBefore("## What you can do")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        val links = mutableListOf<String>()
        show("# READY\n\n$source", screenshotLoader { decoded += it }) { url, _ -> links += url }
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            decoded.any { it.drawable is android.graphics.drawable.BitmapDrawable }
        }
        compose.onNodeWithContentDescription("Trendshift badge showing where VoiceStudio ranks among trending repositories", useUnmergedTree = true).assertExists()
        compose.onNode(hasText("Website", substring = true), useUnmergedTree = true).performTouchInput { click(androidx.compose.ui.geometry.Offset(26f, 8f)) }
        assertTrue(links.toString(), links.any { it.startsWith("https://voicestudio.sh/?") })
        assertTrue(compose.onAllNodes(hasText("[Website]", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        screenshot("reported-voicestudio-hero")
    }

    @Test
    @Config(qualifiers = "w380dp-h1100dp-notnight-mdpi")
    fun `reported FreeLLMAPI provider images remain a centered scrollable grid`() {
        val source = screenshotSource("freellmapi").substringAfter("## Supported providers").substringBefore("## Compatible CLIs")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        show("# Supported providers READY\n\n$source", screenshotLoader { decoded += it })
        compose.waitUntil(10_000) { decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.size >= 11 }
        val images = listOf("Google", "Groq", "Cerebras", "OpenCode Zen").map {
            val node = compose.onNodeWithContentDescription(it, useUnmergedTree = true).fetchSemanticsNode()
            androidx.compose.ui.geometry.Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
        }
        assertTrue("Expected one grid row: $images", images.all { kotlin.math.abs(it.top - images.first().top) < 1f })
        assertTrue(images.zipWithNext().all { (a, b) -> a.right < b.left })
        images.forEach { assertEquals(44f, it.width, 1f) }
        val googleText = compose.onNode(hasText("Google", substring = true), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("Cell label and icon must share the cell center", images.first().center.x, googleText.center.x, 2f)
        screenshot("reported-freellmapi-provider-grid")
        compose.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange))
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(400f, 0f) }
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            compose.onNodeWithContentDescription("OpenCode Zen", useUnmergedTree = true).isDisplayed()
        }
        compose.onNodeWithContentDescription("OpenCode Zen", useUnmergedTree = true).assertIsDisplayed()
        screenshot("reported-freellmapi-provider-grid-scrolled")
    }

    @Test
    @Config(qualifiers = "w380dp-h1000dp-notnight-mdpi")
    fun `reported OmniRoute SVG diagrams render through the actual Markdown image requests`() {
        val source = screenshotSource("omniroute").substringAfter("## The Gateway Keeps Growing").substringBefore("```bash")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        val errors = CopyOnWriteArrayList<coil.request.ErrorResult>()
        show("# The Gateway Keeps Growing READY\n\n$source", screenshotLoader(onError = { errors += it }) { decoded += it })
        try {
            compose.waitUntil(10_000) {
                compose.waitForIdle()
                decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.map { it.request.data }.distinct().size >= 2 || errors.isNotEmpty()
            }
            assertTrue(errors.joinToString { "${it.request.data}: ${it.throwable.stackTraceToString()}" }, errors.isEmpty())
        } finally {
            File("build/reports/readme-corpus/omniroute-image-results.txt").writeText(
                decoded.joinToString("\n") { "${it.request.data}: ${it.drawable.javaClass.name}" } +
                    errors.joinToString("\n") { "${it.request.data}: ${it.throwable.stackTraceToString()}" },
            )
            screenshot("reported-omniroute-diagrams")
            compose.onRoot(useUnmergedTree = true).printToLog("OmniRouteLayout")
        }
        decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.forEach {
            val bitmap = (it.drawable as android.graphics.drawable.BitmapDrawable).bitmap
            val colors = mutableSetOf<Int>()
            for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) colors += bitmap.getPixel(x, y)
            assertTrue("Diagram must have visible content: ${colors.size} colors", colors.size > 40)
        }
        screenshot("reported-omniroute-diagrams")
    }

    private fun nestedImageLoader(onSuccess: (SuccessResult) -> Unit): ImageLoader {
        val context = RuntimeEnvironment.getApplication()
        val manifest = checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/nested-images.json"))
            .use { org.json.JSONArray(it.reader().readText()) }
        val sources = (0 until manifest.length()).associate { index ->
            val asset = manifest.getJSONObject(index)
            val file = asset.getString("file")
            val target = File(context.cacheDir, "nested-${file.replace('/', '-')}")
            target.writeBytes(checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/$file")).use { it.readBytes() })
            asset.getString("src") to Uri.fromFile(target)
        }
        return ImageLoader.Builder(context).eventListener(object : EventListener {
            override fun onSuccess(request: ImageRequest, result: SuccessResult) = onSuccess(result)
        }).components {
            add(Mapper<String, Uri> { data, _ ->
                sources[data] ?: sources.entries.firstOrNull { (src, _) -> data.endsWith("/$src") }?.value
                    ?: Uri.fromFile(File(context.cacheDir, "missing-nested-image"))
            })
        }.build()
    }

    @Test
    @Config(qualifiers = "w380dp-h1600dp-notnight-mdpi")
    fun `original YunX nested screenshots stay in aligned three column rows with captions`() {
        val source = screenshotSource("yunx").substringAfter("## 截图").substringBefore("\n## ")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        show("# 截图 READY\n\n$source", nestedImageLoader { decoded += it })
        try {
            compose.waitUntil(10_000) {
                compose.waitForIdle()
                decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.map { it.request.data }.distinct().size == 6
            }
            val first = listOf("解析输入", "文件列表", "下载管理").map { name ->
                val node = compose.onNodeWithContentDescription(name, useUnmergedTree = true).fetchSemanticsNode()
                androidx.compose.ui.geometry.Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
            }
            assertTrue("First screenshot row was flattened: $first", first.all { kotlin.math.abs(it.top - first.first().top) < 1f })
            assertTrue(first.zipWithNext().all { (a, b) -> a.right < b.left })
            assertTrue("Screenshots must fit their cells: $first", first.all { it.width <= 120f && it.height / it.width > 1.5f })
            val caption = compose.onNodeWithText("分享解析", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(first[1].center.x, caption.center.x, 2f)
            assertTrue(caption.top >= first[1].bottom)
            assertTrue(compose.onAllNodes(hasText(":---", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        } finally {
            screenshot("reported-yunx-nested-screenshots")
        }
    }

    @Test
    @Config(qualifiers = "w380dp-h1600dp-notnight-mdpi")
    fun `original GKD four column image grid uses the table width without an empty right half`() {
        val source = screenshotSource("gkd").substringAfter("## 截图").substringBefore("\n## ")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        show("# 截图 READY\n\n$source", nestedImageLoader { decoded += it })
        try {
            compose.waitUntil(10_000) {
                compose.waitForIdle()
                decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.map { it.request.data }.distinct().size == 8
            }
            val nodes = compose.onAllNodesWithContentDescription("img", useUnmergedTree = true).fetchSemanticsNodes()
            val boxes = nodes.map { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
            assertEquals(8, boxes.size)
            val first = boxes.take(4)
            assertTrue("Expected four aligned screenshot cells: $boxes", first.all { kotlin.math.abs(it.top - first.first().top) < 1f })
            assertTrue(first.zipWithNext().all { (a, b) -> a.right < b.left })
            assertTrue("The last column should reach the right edge or scroll beyond it: $first", first.last().right >= 340f)
            val top = compose.onNodeWithText("截图 READY", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.bottom
            assertTrue("Blank table headers should not create a tall bar", first.first().top - top < 35f)
        } finally {
            screenshot("reported-gkd-nested-screenshots")
        }
    }

    private fun followupLoader(folder: String, decoded: MutableList<SuccessResult>): ImageLoader {
        val context = RuntimeEnvironment.getApplication()
        val manifest = checkNotNull(javaClass.getResourceAsStream("/readme/reported-followups/$folder/images.json"))
            .use { org.json.JSONArray(it.reader().readText()) }
        val sources = (0 until manifest.length()).associate { index ->
            val asset = manifest.getJSONObject(index)
            val path = asset.getString("file")
            val target = File(context.cacheDir, "followup-${path.replace('/', '-')}")
            target.writeBytes(checkNotNull(javaClass.getResourceAsStream("/readme/reported-followups/$path")).use { it.readBytes() })
            asset.getString("src") to Uri.fromFile(target)
        }
        return ImageLoader.Builder(context).eventListener(object : EventListener {
            override fun onSuccess(request: ImageRequest, result: SuccessResult) { decoded += result }
        }).components {
            add(SvgDecoder.Factory())
            add(Mapper<String, Uri> { data, _ -> sources[data] })
        }.build()
    }

    @Test
    @Config(qualifiers = "w380dp-h1000dp-notnight-mdpi")
    fun `original librepods supporter avatars and names remain separate tappable links`() {
        val source = checkNotNull(javaClass.getResourceAsStream("/readme/reported-followups/librepods/README.md"))
            .use { it.reader().readText() }.substringAfter("# Supporters").substringBefore("# Special Thanks")
        val decoded = CopyOnWriteArrayList<SuccessResult>()
        val links = mutableListOf<String>()
        val loader = followupLoader("librepods", decoded)
        try {
            show("# Supporters READY\n\n$source", loader) { url, _ -> links += url }
            compose.waitUntil(10_000) {
                compose.waitForIdle()
                decoded.filter { it.drawable is android.graphics.drawable.BitmapDrawable }.map { it.request.data }.distinct().size == 11
            }
            val labels = compose.onAllNodes(hasText("@", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals(11, labels.size)
            labels.forEach { node ->
                val text = node.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }
                assertTrue("Leaked link syntax: $text", text.trim().matches(Regex("@[A-Za-z0-9]+")))
            }
            val avatars = compose.onAllNodesWithContentDescription("picture", useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals(11, avatars.size)
            avatars.forEach { assertEquals(48, it.size.width); assertEquals(48, it.size.height) }
            val name = compose.onNode(hasText("@davdroman", substring = true), useUnmergedTree = true)
            val nameBounds = name.fetchSemanticsNode().boundsInRoot
            val avatarBounds = avatars.first().boundsInRoot
            assertEquals(avatarBounds.center.x, nameBounds.center.x, 2f)
            assertTrue("Name must follow the image break", nameBounds.top >= avatarBounds.bottom)
            compose.onAllNodesWithContentDescription("picture", useUnmergedTree = true)[0].performClick()
            name.performTouchInput { click(androidx.compose.ui.geometry.Offset(center.x, height - 4f)) }
            assertEquals(listOf("https://github.com/davdroman", "https://github.com/davdroman"), links)
        } finally {
            screenshot("reported-librepods-supporters")
            loader.shutdown()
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
