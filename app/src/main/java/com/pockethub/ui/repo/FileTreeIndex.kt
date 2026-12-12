package com.pockethub.ui.repo

import com.pockethub.data.remote.GitHubApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class FileTreeRow(val entry: GitHubApi.GitTreeEntry, val depth: Int)

/** Immutable directory/search order, prepared once per tree on a worker dispatcher. */
internal class FileTreeIndex private constructor(
    private val children: Map<String, List<GitHubApi.GitTreeEntry>>,
    private val searchOrder: List<FileTreeRow>,
) {
    suspend fun rows(expanded: Set<String>, query: String): List<FileTreeRow> {
        val context = currentCoroutineContext()
        val needle = query.trim()
        if (needle.isNotEmpty()) {
            return buildList {
                searchOrder.forEachIndexed { i, row ->
                    if (i % 128 == 0) context.ensureActive()
                    if (row.entry.path.contains(needle, ignoreCase = true)) add(row)
                }
            }
        }
        // Use a stack so deeply nested repositories cannot overflow the call stack.
        return buildList {
            val pending = ArrayDeque<FileTreeRow>()
            children[""].orEmpty().asReversed().forEach { pending.addLast(FileTreeRow(it, 0)) }
            while (pending.isNotEmpty()) {
                if (size % 128 == 0) context.ensureActive()
                val row = pending.removeLast()
                add(row)
                if (row.entry.type == "tree" && row.entry.path in expanded) {
                    children[row.entry.path].orEmpty().asReversed().forEach {
                        pending.addLast(FileTreeRow(it, row.depth + 1))
                    }
                }
            }
        }
    }

    companion object {
        suspend fun create(tree: List<GitHubApi.GitTreeEntry>): FileTreeIndex {
            val context = currentCoroutineContext()
            val unique = linkedMapOf<String, GitHubApi.GitTreeEntry>()
            tree.forEachIndexed { i, entry ->
                if (i % 128 == 0) context.ensureActive()
                if (entry.path.isNotEmpty() && (entry.type == "tree" || entry.type == "blob")) {
                    unique.putIfAbsent(entry.path, entry)
                }
            }
            var comparisons = 0
            val sorted = unique.values.map { it to it.path.lowercase() }.sortedWith { a, b ->
                if (comparisons++ % 1024 == 0) context.ensureActive()
                a.second.compareTo(b.second)
            }
            val directories = mutableMapOf<String, MutableList<GitHubApi.GitTreeEntry>>()
            val files = mutableMapOf<String, MutableList<GitHubApi.GitTreeEntry>>()
            val searchOrder = ArrayList<FileTreeRow>(sorted.size)
            sorted.forEachIndexed { i, (entry, _) ->
                if (i % 128 == 0) context.ensureActive()
                val parent = entry.path.substringBeforeLast('/', "")
                val target = if (entry.type == "tree") directories else files
                target.getOrPut(parent) { mutableListOf() }.add(entry)
                searchOrder.add(FileTreeRow(entry, entry.path.count { it == '/' }.coerceAtMost(4)))
            }
            val children = mutableMapOf<String, List<GitHubApi.GitTreeEntry>>()
            (directories.keys + files.keys).forEach { parent ->
                context.ensureActive()
                children[parent] = directories[parent].orEmpty() + files[parent].orEmpty()
            }
            return FileTreeIndex(children, searchOrder)
        }

        fun ancestors(path: String): Set<String> = buildSet {
            var slash = path.indexOf('/')
            while (slash >= 0) {
                if (slash > 0) add(path.substring(0, slash))
                slash = path.indexOf('/', slash + 1)
            }
        }
    }
}
