package com.pockethub.ui.markdown

// Link classification, resolvers and badge detection. Split out of MarkdownText.kt.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

enum class LinkKind {
    /** Same-host GitHub repository — `https://github.com/<owner>/<repo>` or `.../<owner>/<repo>/…` */
    GITHUB_REPO,

    /** Same-host GitHub user/organization profile page. */
    GITHUB_USER,

    /** Issue or PR on GitHub. */
    GITHUB_ISSUE,

    /** Commit on GitHub. */
    GITHUB_COMMIT,

    /** Direct asset a user can download — `.apk`/`.zip`/`.tar.gz`/`.dmg`/… or
     *  `raw.githubusercontent.com` / `releases/download/…` URLs. */
    DOWNLOADABLE,

    /** An image that was wrapped in a link and is being clicked via its container. */
    IMAGE,

    /** Bare image URL — clickable to open the image in browser. */
    IMAGE_URL,

    /** Everything else (websites, gists, markdown files, etc.). */
    EXTERNAL,
}

/**
 * Classify an absolute URL into a [LinkKind]. URL is assumed already absolute (http/https).
 */
internal fun classifyLink(url: String): LinkKind {
    val u = url.lowercase()
    if (u.startsWith("https://github.com/") || u.startsWith("http://github.com/")) {
        val path = u.substringAfter("github.com/", "").removePrefix("/").trimEnd('/')
        val parts = path.split('/').filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> LinkKind.EXTERNAL
            parts.size == 1 -> LinkKind.GITHUB_USER
            parts.size == 2 -> LinkKind.GITHUB_REPO
            parts.size >= 3 -> when (parts[2]) {
                "issues", "pull" -> LinkKind.GITHUB_ISSUE
                "commit", "commits", "tree", "blob" -> LinkKind.GITHUB_REPO
                "pulls" -> LinkKind.GITHUB_ISSUE
                else -> LinkKind.GITHUB_REPO
            }
            else -> LinkKind.EXTERNAL
        }
    }
    if (u.startsWith("https://raw.githubusercontent.com/")) return LinkKind.DOWNLOADABLE
    if (u.contains("/releases/download/")) return LinkKind.DOWNLOADABLE
    val ext = u.substringBefore('?', u).substringAfterLast('/', "").substringAfterLast('.', "").lowercase()
    if (ext in DOWNLOADABLE_EXTS) return LinkKind.DOWNLOADABLE
    if (ext in IMAGE_EXTS) return LinkKind.IMAGE_URL
    return LinkKind.EXTERNAL
}

internal val DOWNLOADABLE_EXTS = setOf(
    "apk", "zip", "gz", "tgz", "tar", "7z", "rar", "bz2", "xz",
    "dmg", "pkg", "deb", "rpm", "msi", "exe", "ipa",
    "jar", "aar", "war",
    "pdf", "epub", "mobi", "azw3",
)
internal val IMAGE_EXTS = setOf(
    "png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "ico",
)

/**
 * Resolve a raw GitHub reference to an absolute URL.
 *  - absolute http(s) → returned as-is
 *  - `#123`            → https://github.com/<owner/repo>/issues/123  (needs repoContext)
 *  - `@user`           → https://github.com/<user>
 *  - `owner/repo` or `owner/repo#123` → https://github.com/...
 *  - 40-hex-char SHA   → https://github.com/<repo>/commit/<sha>  (needs repoContext)
 *  - otherwise         → null (will be rendered as plain text)
 */
fun interface LinkResolver {
    operator fun invoke(ref: String): String?
}

private val ISSUE_NUMBER_REGEX = Regex("\\d+")
private val GITHUB_USER_REGEX = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")
private val DOCUMENT_EXTENSION_REGEX = Regex("\\.(md|markdown|txt|rst|adoc)$", RegexOption.IGNORE_CASE)
private val RELATIVE_PATH_REGEX = Regex("^(?:\\.{0,2}/)?[A-Za-z0-9_./\\-]+$")
private val REPOSITORY_REFERENCE_REGEX = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:#(\\d+))?$")
private val COMMIT_SHA_REGEX = Regex("^[0-9a-f]{40}$")

@Composable
internal fun rememberLinkResolver(repoContext: String?): LinkResolver = remember(repoContext) {
    LinkResolver { ref ->
        val raw = ref.trim()
        if (raw.isEmpty()) return@LinkResolver null
        if (raw.startsWith("http://") || raw.startsWith("https://")) return@LinkResolver raw
        if (raw.startsWith("mailto:")) return@LinkResolver raw
        val gh = "https://github.com"
        if (raw.startsWith("#")) {
            val num = raw.removePrefix("#").trim()
            if (repoContext != null && ISSUE_NUMBER_REGEX.matches(num)) {
                return@LinkResolver "$gh/$repoContext/issues/$num"
            }
            return@LinkResolver null
        }
        if (raw.startsWith("@")) {
            val user = raw.removePrefix("@")
            if (GITHUB_USER_REGEX.matches(user)) return@LinkResolver "$gh/$user"
            return@LinkResolver null
        }
        // Treat the URL as relative to repo if it starts with `/` or `./` or `../`.
        if ((raw.startsWith("/") || raw.startsWith("./") || raw.startsWith("../")) && repoContext != null) {
            return@LinkResolver "$gh/$repoContext/${raw.removePrefix("./")}"
        }
        // Relative doc/file links without a ./ prefix: `README_zh-CN.md`,
        // `docs/faq.md`. Disambiguate them from owner/repo references.
        val lastSegment = raw.substringAfterLast('/')
        if (repoContext != null && !raw.contains(':') &&
            RELATIVE_PATH_REGEX.matches(raw)
        ) {
            val slashCount = raw.count { it == '/' }
            val isFile = (slashCount <= 1 && DOCUMENT_EXTENSION_REGEX.containsMatchIn(lastSegment)) || slashCount >= 2
            if (isFile) return@LinkResolver "$gh/$repoContext/${raw.removePrefix("./")}"
        }
        val repoIssue = REPOSITORY_REFERENCE_REGEX.matchEntire(raw)
        if (repoIssue != null) {
            val (owner, name, num) = repoIssue.destructured
            return@LinkResolver if (num.isNotEmpty()) "$gh/$owner/$name/issues/$num" else "$gh/$owner/$name"
        }
        if (COMMIT_SHA_REGEX.matches(raw) && repoContext != null) {
            return@LinkResolver "$gh/$repoContext/commit/$raw"
        }
        null
    }
}

// ── Image resolver ───────────────────────────────────────────────────

/**
 * Resolve an image `src` to an absolute, Coil-loadable URL.
 *  - absolute http(s) / `//` / `data:` → returned (near-)as-is
 *  - relative path (e.g. `docs/shot.png`, `./a/b.gif`, `/assets/x.png`)
 *    → `https://raw.githubusercontent.com/<owner>/<repo>/<defaultBranch>/<path>`
 *    so README screenshots that use repo-relative URLs actually load.
 */
fun interface ImageResolver {
    operator fun invoke(src: String): String
}

private val PARENT_PATH_REGEX = Regex("(?:\\.\\./)+")

// github.com/<owner>/<repo>/blob/<ref>/<path>?raw=true → raw CDN. Coil cannot
// decode the HTML page GitHub serves for a blob URL; the file itself does load.
private val GITHUB_BLOB_URL_REGEX = Regex(
    "^https://github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/([^/]+)/(.+?)(?:\\?raw=true)?$",
)

internal fun String.toRawGithubUrl(): String? {
    val match = GITHUB_BLOB_URL_REGEX.matchEntire(this) ?: return null
    val (owner, repo, ref, path) = match.destructured
    return "https://raw.githubusercontent.com/$owner/$repo/$ref/$path"
}

@Composable
internal fun rememberImageResolver(repoContext: String?, defaultBranch: String?): ImageResolver =
    remember(repoContext, defaultBranch) {
        ImageResolver { src ->
            val raw = src.trim()
            if (raw.isEmpty()) return@ImageResolver raw
            if (raw.startsWith("http://") || raw.startsWith("https://")) {
                return@ImageResolver raw.toRawGithubUrl() ?: raw
            }
            if (raw.startsWith("//")) return@ImageResolver "https:$raw".let { it.toRawGithubUrl() ?: it }
            if (raw.startsWith("data:")) return@ImageResolver raw
            if (repoContext.isNullOrBlank()) return@ImageResolver raw
            val parts = repoContext.split("/")
            val owner = parts.getOrNull(0)
            val repo = parts.getOrNull(1)
            if (owner.isNullOrBlank() || repo.isNullOrBlank()) return@ImageResolver raw
            val branch = defaultBranch?.ifBlank { null } ?: "main"
            val path = raw.removePrefix("./").removePrefix("/").replace(PARENT_PATH_REGEX, "")
            "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
        }
    }

/**
 * GitHub avatar hosts: profile avatars / identicons render at the small wall
 * size regardless of intrinsic pixels (the CDN serves up-to-460px originals;
 * contributor walls expect ~40-100dp cells). Full-width rendering of these
 * was the "贡献墙一张头像占一屏" bug.
 */
internal fun isAvatarUrl(url: String): Boolean {
    val u = url.lowercase()
    return u.contains("avatars.githubusercontent.com") ||
        u.contains("avatars0.githubusercontent.com") ||
        u.contains("avatars1.githubusercontent.com") ||
        u.contains("avatars2.githubusercontent.com") ||
        u.contains("avatars3.githubusercontent.com") ||
        u.contains("github.com/identicons") ||
        u.contains("github.com/ghost.png")
}

/**
 * Contributor-wall services render a grid of MANY avatars as ONE image
 * (contrib.rocks serves an 812×608 SVG for ~150 contributors). GitHub shows
 * them at full column width; the generic "square-ish large logo ≤200dp" cap
 * made them a small centered island with huge margins.
 */
internal fun isContributorWallUrl(url: String): Boolean {
    val u = url.lowercase()
    return u.contains("contrib.rocks") || u.contains("contributors-img") || u.contains("contrib.nnz.fun")
}

/** Heuristic: does this URL look like a tiny status badge (shields.io, CI, etc.)? */internal fun isBadgeUrl(url: String): Boolean {
    val u = url.lowercase()
    if (u.contains("img.shields.io") || u.contains("shields.io")) return true
    if (u.contains("badge.fury.io")) return true
    if (u.contains("travis-ci.org") || u.contains("travis-ci.com")) return true
    if (u.contains("codecov.io") || u.contains("coveralls.io")) return true
    if (u.contains("circleci.com") || u.contains("badgen.net")) return true
    if (u.contains("gitter.im")) return true
    if (u.contains("/badge/")) return true
    // Corpus-observed badge hosts/shapes: codetriage, generic *badge.svg
    // endpoints, weblate engage badges.
    if (u.contains("codetriage.com") || u.contains("/badges/") || u.contains("/badge.")) return true
    if (u.endsWith("badge.svg") || u.contains("svg-badge")) return true
    if (u.contains("/buildstatus") || u.contains("/status-badge")) return true
    if (u.contains("actions/workflows") && u.contains("badge")) return true
    if ((u.contains("opencollective.com") || u.contains("snyk.io") || u.contains("app.codacy.com") || u.contains("deepscan.io")) && u.contains("badge")) return true
    if (u.contains("lgtm.com") || u.contains("lgtm.app")) return true
    return false
}

// ── Rich inline rendering ───────────────────────────────────────────

// Match at the current offset with matchAt; do not copy the remaining paragraph.
// Whitespace includes newlines from HTML <a><img></a> badge markup.
internal val WRAPPED_IMG_PATTERN = Regex("\\[\\s*!\\[([^\\]]*)\\]\\(\\s*([^)]+?)\\s*\\)\\s*\\]\\(\\s*([^)]+?)\\s*\\)")
internal val STANDALONE_IMG_PATTERN = Regex("!\\[([^\\]]*)\\]\\(\\s*([^)]+?)\\s*\\)")

/** Optional GFM destination title: `(src "tooltip")` / `(src 'tooltip')`. */
private val LINK_TITLE_SUFFIX = Regex("\\s+[\"'][^\"']*[\"']\\s*$")

internal fun stripLinkTitle(url: String): String = url.replace(LINK_TITLE_SUFFIX, "")
