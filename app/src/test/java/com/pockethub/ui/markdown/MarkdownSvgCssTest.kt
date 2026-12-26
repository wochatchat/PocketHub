package com.pockethub.ui.markdown

import org.junit.Assert.*
import org.junit.Test

class MarkdownSvgCssTest {
    @Test
    fun `root palette resolves class attributes inline attributes and app theme`() {
        val source = "<svg><style>:root{--bg:#fafafa;--ink:#123456;}" +
            "@media (prefers-color-scheme: dark){:root{--bg:#111111;--ink:#eeeeee;}}" +
            ".bg{fill:var(--bg)} .ink{fill:var(--ink)}</style><rect class=\"bg\"/>" +
            "<path fill=\"var(--ink)\"/><text style=\"fill:var(--ink)\">hello</text></svg>"
        val light = resolveMarkdownSvgCss(source, false)
        val dark = resolveMarkdownSvgCss(source, true)
        assertTrue(light, light.contains("fill:#fafafa") && light.contains("fill=\"#123456\""))
        assertTrue(dark, dark.contains("fill:#111111") && dark.contains("fill=\"#eeeeee\""))
        assertFalse(light.contains("var("))
        assertFalse(dark.contains("var("))
    }

    @Test
    fun `nested fallback functions aliases and cycles have bounded resolution`() {
        val source = "<svg><style>:root{--base:#ff0000;--alias:var(--base);--a:var(--b);--b:var(--a);}" +
            ".x{fill:var(--alias);stroke:var(--missing, rgba(1,2,3,0.5));color:var(--a)}</style></svg>"
        val resolved = resolveMarkdownSvgCss(source, false)
        assertTrue(resolved, resolved.contains("fill:#ff0000"))
        assertTrue(resolved, resolved.contains("stroke:rgba(1,2,3,0.5)"))
        assertTrue(resolved.length < source.length * 2)
        val plain = "<svg><path fill=\"red\"/></svg>"
        assertSame(plain, resolveMarkdownSvgCss(plain, true))
    }

    @Test
    fun `real OmniRoute diagrams have no unresolved palette variables in either theme`() {
        for (name in listOf("readme-hero.svg", "readme-lts-rail.svg", "works-zero-config.svg")) {
            val source = checkNotNull(javaClass.getResourceAsStream("/readme/screenshot-regressions/omniroute/$name"))
                .use { it.reader().readText() }
            for (dark in listOf(false, true)) {
                val resolved = resolveMarkdownSvgCss(source, dark)
                assertFalse("$name dark=$dark", resolved.contains("var("))
                assertTrue("$name dark=$dark", resolved.contains(if (dark) "#11120f" else "#f3f1e9"))
                assertTrue(resolved.contains("<use href=\"#g0\""))
            }
        }
    }
}
