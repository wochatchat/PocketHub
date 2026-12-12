package com.pockethub.ui.repo

import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class FileTreeIndexTest {
    private fun entry(path: String, type: String = "blob") = GitHubApi.GitTreeEntry(path = path, type = type)

    @Test
    fun `directories precede files and only expanded descendants are shown`() = runTest {
        val index = FileTreeIndex.create(listOf(
            entry("z.txt"), entry("src/z.kt"), entry("src/A.kt"), entry("a.txt"),
            entry("src", "tree"), entry("Docs", "tree"), entry("Docs/guide.md"),
        ))
        assertEquals(listOf("Docs", "src", "a.txt", "z.txt"), index.rows(emptySet(), "").map { it.entry.path })
        val expanded = index.rows(setOf("src"), "")
        assertEquals(listOf("Docs", "src", "src/A.kt", "src/z.kt", "a.txt", "z.txt"), expanded.map { it.entry.path })
        assertEquals(listOf(0, 0, 1, 1, 0, 0), expanded.map { it.depth })
        assertEquals(4, index.rows(emptySet(), "").size)
    }

    @Test
    fun `search includes collapsed paths ignores case and trims query`() = runTest {
        val index = FileTreeIndex.create(listOf(entry("src", "tree"), entry("src/Foo.kt"), entry("Docs/foo.md")))
        assertEquals(listOf("Docs/foo.md", "src/Foo.kt"), index.rows(emptySet(), " FOO ").map { it.entry.path })
        assertTrue(index.rows(emptySet(), "no-match").isEmpty())
        assertEquals(listOf("src"), index.rows(emptySet(), "   ").map { it.entry.path })
    }

    @Test
    fun `clearing search keeps expansion state and path identities`() = runTest {
        val file = entry("src/main/A.kt")
        val tree = listOf(entry("src", "tree"), entry("src/main", "tree"), file, entry("README.md"))
        val index = FileTreeIndex.create(tree)
        val expanded = FileTreeIndex.ancestors(file.path)
        val before = index.rows(expanded, "")
        assertEquals(setOf("src", "src/main"), expanded)
        assertSame(file, index.rows(expanded, "a.kt").single().entry)
        assertEquals(before, index.rows(expanded, ""))
        assertTrue(FileTreeIndex.ancestors("README.md").isEmpty())
    }

    @Test
    fun `duplicate and unsupported paths cannot produce duplicate lazy keys`() = runTest {
        val index = FileTreeIndex.create(listOf(entry("a"), entry("a"), entry(""), entry("module", "commit")))
        assertEquals(listOf("a"), index.rows(emptySet(), "").map { it.entry.path })
        assertEquals(listOf("a"), index.rows(emptySet(), "a").map { it.entry.path })
    }

    @Test
    fun `large trees support repeated searches and expansions without rebuilding`() = runTest {
        for (size in listOf(5_000, 20_000)) {
            val tree = buildList {
                repeat(100) { folder ->
                    add(entry("dir$folder", "tree"))
                    repeat(size / 100 - 1) { file -> add(entry("dir$folder/file$file.kt")) }
                }
            }
            val index = FileTreeIndex.create(tree)
            assertEquals(100, index.rows(emptySet(), "").size)
            assertEquals(size / 100 + 99, index.rows(setOf("dir0"), "").size)
            assertEquals(size / 100 - 1, index.rows(emptySet(), "dir42/").size)
            assertEquals(size, index.rows((0 until 100).mapTo(mutableSetOf()) { "dir$it" }, "").size)
        }
    }

    @Test
    fun `cancelled index and search stop before publishing results`() = runTest {
        val tree = List(5_000) { entry("file$it") }
        val index = FileTreeIndex.create(tree)
        var published = false
        val build = launch {
            cancel()
            FileTreeIndex.create(tree)
            published = true
        }
        build.join()
        val search = launch {
            cancel()
            index.rows(emptySet(), "file")
            published = true
        }
        search.join()
        assertTrue(build.isCancelled)
        assertTrue(search.isCancelled)
        assertFalse(published)
    }
}
