package com.pockethub.ui.repo

import android.util.Base64
import com.pockethub.util.getCappedText
import com.pockethub.util.userMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import retrofit2.HttpException
import javax.inject.Inject

/**
 * Simple file-tree browser backed by GitHub's Contents API.
 *
 * Maintains a path stack so users can navigate into directories and back out.
 */
@HiltViewModel
class CodeBrowserViewModel internal constructor(
    private val api: GitHubApi,
    private val json: Json,
    private val reportError: (String, Exception) -> Unit,
    private val publicOkHttp: OkHttpClient,
    private val workerDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default,
) : ViewModel(), FullScreenViewerHost {
    @Inject constructor(
        api: GitHubApi,
        json: Json,
        issueReporter: com.pockethub.data.reporting.IssueReporter,
        @javax.inject.Named("publicOkHttp") publicOkHttp: OkHttpClient,
    ) : this(api, json, { action, error -> issueReporter.reportError("Code", action, error) }, publicOkHttp)

    /** Per-path last commit info (message + date), cached across navigations. */
    data class LastCommit(
        val message: String,
        val dateIso: String,
    )

    data class State(
        val owner: String = "",
        val repo: String = "",
        val ref: String? = null,
        val currentPath: String = "",
        val pathStack: List<String> = listOf(""),   // includes "" as root
        val entries: List<GitHubApi.ContentEntry> = emptyList(),
        /** True when GitHub reported the repository itself has no commits (409). */
        val repositoryEmpty: Boolean = false,
        val isLoading: Boolean = false,
        val viewingFile: GitHubApi.ContentEntry? = null,
        val fileContent: String? = null,            // decoded text (binary files stay null)
        val error: String? = null,
        /** Available branches (lazy-loaded once for the branch switcher). */
        val branches: List<GitHubApi.Branch> = emptyList(),
        val isLoadingBranches: Boolean = false,
        /** Map of entry.path → last commit for the currently visible directory. */
        val lastCommits: Map<String, LastCommit> = emptyMap(),
        /** Full recursive file tree (for the full-screen viewer's tree panel). */
        val fullTree: List<GitHubApi.GitTreeEntry> = emptyList(),
        val isLoadingTree: Boolean = false,
        /** GitHub caps the recursive tree at 100k entries / 7MB — flag it when hit. */
        val treeTruncated: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    override val state: StateFlow<State> = _state.asStateFlow()

    private val commits = DirectoryCommitLoader(
        scope = viewModelScope,
        fetch = { key, path ->
            val commit = api.getCommits(key.owner, key.repo, perPage = 1, sha = key.ref, path = path)
                .firstOrNull()?.commit
            (commit?.committer?.date ?: commit?.author?.date)?.let { LastCommit("", it) }
        },
        publish = { key, results ->
            _state.update { current ->
                if (current.owner == key.owner && current.repo == key.repo &&
                    current.ref == key.ref && current.currentPath == key.directory
                ) current.copy(lastCommits = results) else current
            }
        },
    )
    private var directoryJob: Job? = null
    private var fileJob: Job? = null
    private var treeJob: Job? = null
    private var branchesJob: Job? = null
    private var treeLoaded = false
    private var directoryRequestId = 0
    private var fileRequestId = 0
    private var treeRequestId = 0
    private var branchesRequestId = 0

    fun init(owner: String, repo: String, ref: String? = null) {
        if (_state.value.owner == owner && _state.value.repo == repo) {
            // already initialized — just refresh current dir
            refreshCurrent()
            return
        }
        invalidateTree()
        branchesJob?.cancel()
        branchesRequestId++
        _state.update { State(owner = owner, repo = repo, ref = ref) }
        listDir("")
    }

    /** Called when the parent repo changes — resets Code tab branch to avoid
     *  carrying over the previous repo's selection. */
    fun resetRef() {
        if (_state.value.ref == null) return
        invalidateTree()
        commits.clearCache()
        _state.update { it.copy(ref = null, fullTree = emptyList(), treeTruncated = false, isLoadingTree = false, lastCommits = emptyMap()) }
        listDir("")
    }

    private fun refreshCurrent() {
        val s = _state.value
        listDir(s.currentPath)
    }

    fun listDir(path: String) {
        directoryJob?.cancel()
        fileJob?.cancel()
        commits.reset()
        fileRequestId++
        val requestId = ++directoryRequestId
        val snapshot = _state.value
        directoryJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, viewingFile = null, fileContent = null, lastCommits = emptyMap()) }
            try {
                val element = if (path.isBlank()) {
                    api.getRootContents(snapshot.owner, snapshot.repo, snapshot.ref)
                } else {
                    api.getContents(snapshot.owner, snapshot.repo, path, snapshot.ref)
                }
                val list: List<GitHubApi.ContentEntry> = when (element) {
                    is JsonArray -> json.decodeFromJsonElement<List<GitHubApi.ContentEntry>>(element)
                    is JsonObject -> listOf(json.decodeFromJsonElement<GitHubApi.ContentEntry>(element))
                    else -> emptyList()
                }
                val sorted = withContext(workerDispatcher) {
                    list.sortedWith(compareBy<GitHubApi.ContentEntry>
                        { if (it.type == "dir") 0 else 1 }
                        .thenBy { it.name.lowercase() })
                }
                currentCoroutineContext().ensureActive()
                if (requestId != directoryRequestId) return@launch
                val newStack = if (path == snapshot.currentPath) snapshot.pathStack else buildPathStack(path)
                _state.update {
                    it.copy(
                        entries = sorted,
                        repositoryEmpty = false,
                        currentPath = path,
                        pathStack = newStack,
                        isLoading = false,
                    )
                }
                commits.reset(
                    DirectoryCommitLoader.Key(snapshot.owner, snapshot.repo, snapshot.ref, path),
                    sorted.map { it.path },
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (requestId != directoryRequestId) return@launch
                if (e.code() != 409) reportError("loadDir", e)
                // GitHub returns 409 ("Git Repository is empty") for the Contents
                // API root of a newly-created repository. It is a valid empty
                // directory, not an error placeholder.
                if (e.code() == 409) {
                    _state.update {
                        it.copy(
                            entries = emptyList(),
                            repositoryEmpty = path.isEmpty(),
                            currentPath = path,
                            pathStack = buildPathStack(path),
                            isLoading = false,
                            error = null,
                            lastCommits = emptyMap(),
                        )
                    }
                } else {
                    _state.update { it.copy(isLoading = false, error = e.userMessage("Failed to list contents")) }
                }
            } catch (e: Exception) {
                if (requestId != directoryRequestId) return@launch
                reportError("loadDir", e)
                _state.update { it.copy(isLoading = false, error = e.userMessage("Failed to list contents")) }
            }
        }
    }

    /** Push one segment onto the path stack and list the resulting dir. */
    fun openDir(name: String) {
        val s = _state.value
        val newPath = if (s.currentPath.isBlank()) name else "${s.currentPath}/$name"
        listDir(newPath)
    }

    /** Pop one segment off the stack — returns to parent dir. */
    fun popDir(): Boolean {
        val s = _state.value
        if (s.currentPath.isBlank()) return false
        val parent = s.currentPath.substringBeforeLast('/', "")
        listDir(parent)
        return true
    }

    /** Open a single file: fetch its content (ContentEntry with base64) and show inline. */
    override fun openFile(entry: GitHubApi.ContentEntry) {
        fileJob?.cancel()
        val requestId = ++fileRequestId
        val snapshot = _state.value
        fileJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, viewingFile = entry, error = null) }
            try {
                val element = api.getContents(snapshot.owner, snapshot.repo, entry.path, snapshot.ref)
                if (element !is JsonObject) {
                    if (requestId == fileRequestId) _state.update { it.copy(isLoading = false) }
                    return@launch
                }
                val fetched = json.decodeFromJsonElement<GitHubApi.ContentEntry>(element)
                // GitHub omits base64 content for files >1MB (encoding stays
                // "none") — fall back to the raw download URL instead of
                // mislabeling the file as binary. Decode and raw-read off the
                // main thread; the same shared client preserves its connection pool.
                val decoded: String? = withContext(Dispatchers.IO) {
                    when {
                        com.pockethub.util.FileTypes.isKnownBinary(fetched.path) -> null
                        fetched.encoding == "base64" && fetched.content.isNotBlank() -> {
                            runCatching {
                                Base64.decode(fetched.content.replace("\n", ""), Base64.DEFAULT)
                                    .toString(Charsets.UTF_8)
                            }.getOrNull()
                        }
                        fetched.encoding != "base64" -> fetched.downloadUrl?.let { rawUrl ->
                            try {
                                val request = Request.Builder().url(rawUrl).build()
                                publicOkHttp.getCappedText(request)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }
                        else -> null
                    }
                }
                val binary = decoded?.let { content ->
                    withContext(workerDispatcher) {
                        com.pockethub.util.FileTypes.looksBinary(content)
                    }
                } ?: true
                if (requestId != fileRequestId) return@launch
                _state.update {
                    it.copy(isLoading = false, viewingFile = fetched, fileContent = if (binary) null else decoded)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != fileRequestId) return@launch
                reportError("loadFile", e)
                _state.update { it.copy(isLoading = false, error = e.userMessage("Failed to load file")) }
            }
        }
    }

    fun closeFile() {
        fileJob?.cancel()
        fileRequestId++
        _state.update { it.copy(viewingFile = null, fileContent = null) }
    }

    /**
     * Handle a system-back press inside the code browser.
     * Returns true when the press was consumed (closed file or popped a directory),
     * false when already at the repository root (caller should navigate back).
     */
    fun handleBack(): Boolean {
        val s = _state.value
        return when {
            s.viewingFile != null -> { closeFile(); true }
            s.currentPath.isNotBlank() -> { popDir(); true }
            else -> false
        }
    }

    /** Lazy-load the branch list (only fetched once per repo). */
    fun loadBranches() {
        val s = _state.value
        if (s.owner.isBlank() || s.branches.isNotEmpty() || s.isLoadingBranches) return
        val requestId = ++branchesRequestId
        _state.update { it.copy(isLoadingBranches = true) }
        branchesJob = viewModelScope.launch {
            try {
                val branches = api.getBranches(s.owner, s.repo, perPage = 100)
                currentCoroutineContext().ensureActive()
                if (requestId == branchesRequestId) {
                    _state.update { it.copy(branches = branches, isLoadingBranches = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (requestId == branchesRequestId) _state.update { it.copy(isLoadingBranches = false) }
            }
        }
    }

    /** Switch the browsed ref (branch) and reload the tree from its root. */
    fun switchRef(ref: String) {
        val s = _state.value
        if (s.ref == ref) return
        invalidateTree()
        commits.clearCache()
        _state.update { it.copy(ref = ref, viewingFile = null, fileContent = null, lastCommits = emptyMap(), fullTree = emptyList(), isLoadingTree = false, treeTruncated = false) }
        listDir("")
    }

    /**
     * Fetch the full recursive file tree once per ref (used by the full-screen
     * viewer's file-tree panel). Cached in [State.fullTree] until the ref changes.
     */
    override fun loadTree() {
        val s = _state.value
        if (s.owner.isBlank() || treeLoaded || s.isLoadingTree) return
        val requestId = ++treeRequestId
        _state.update { it.copy(isLoadingTree = true) }
        treeJob = viewModelScope.launch {
            try {
                val resp = api.getGitTree(s.owner, s.repo, s.ref ?: "HEAD")
                val tree = withContext(workerDispatcher) {
                    resp.tree.filter { it.type == "blob" || it.type == "tree" }
                }
                currentCoroutineContext().ensureActive()
                if (requestId != treeRequestId) return@launch
                treeLoaded = true
                _state.update {
                    it.copy(fullTree = tree, isLoadingTree = false, treeTruncated = resp.truncated)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != treeRequestId) return@launch
                reportError("loadTree", e)
                _state.update { it.copy(isLoadingTree = false) }
            }
        }
    }

    private fun invalidateTree() {
        treeJob?.cancel()
        treeRequestId++
        treeLoaded = false
    }

    /** Called only for paths actually visible in the directory list. */
    fun showVisibleCommits(owner: String, repo: String, ref: String?, directory: String, paths: List<String>) {
        val s = _state.value
        if (s.owner != owner || s.repo != repo || s.ref != ref || s.currentPath != directory) return
        if (s.isLoading || s.viewingFile != null) return
        commits.show(paths)
    }

    fun pauseVisibleCommits() = commits.show(emptyList())

    private fun buildPathStack(path: String): List<String> {
        if (path.isBlank()) return listOf("")
        val parts = path.split("/")
        val stack = mutableListOf("")
        var acc = ""
        parts.forEach { part ->
            acc = if (acc.isBlank()) part else "$acc/$part"
            stack.add(acc)
        }
        return stack
    }
}
