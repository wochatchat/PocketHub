package com.pockethub.ui.offline

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.data.offline.OfflineRepoManager
import com.pockethub.data.offline.OfflineRepoTree
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.repo.CodeBrowserViewModel
import com.pockethub.ui.repo.FullScreenFileViewer
import com.pockethub.ui.repo.FullScreenViewerHost
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Serves the shared full-screen code viewer from an extracted zip archive —
 * same [CodeBrowserViewModel.State] shape and [FullScreenViewerHost] contract
 * as the GitHub-backed [CodeBrowserViewModel], so the IDE-style UI (file tree
 * + syntax-highlighted body) is reused verbatim. Everything is local: no
 * network is touched in this screen.
 */
@HiltViewModel
class OfflineCodeViewModel internal constructor(
    private val loadOfflineTree: suspend (String) -> OfflineRepoTree?,
    private val readOfflineText: suspend (File, String) -> String?,
    savedStateHandle: SavedStateHandle,
) : ViewModel(), FullScreenViewerHost {
    @Inject constructor(
        offlineRepo: OfflineRepoManager,
        savedStateHandle: SavedStateHandle,
    ) : this(offlineRepo::loadTree, offlineRepo::readText, savedStateHandle)

    private val url: String = checkNotNull(savedStateHandle["url"])
    private val displayName: String = savedStateHandle.get<String>("name").orEmpty()

    /** Resolved extraction root; null until [loadTree] finished (or failed). */
    private var root: File? = null

    private val _state = MutableStateFlow(CodeBrowserViewModel.State(repo = displayName))
    override val state: StateFlow<CodeBrowserViewModel.State> = _state.asStateFlow()

    private var treeLoaded = false
    private var fileJob: Job? = null
    private var fileRequest = 0L

    override fun loadTree() {
        if (treeLoaded || _state.value.isLoadingTree) return
        // Claim synchronously: two callers before the launch runs still share one load.
        _state.update { it.copy(isLoadingTree = true, isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val tree = loadOfflineTree(url) ?: throw java.io.IOException("Offline archive is missing")
                currentCoroutineContext().ensureActive()
                root = tree.root
                treeLoaded = true
                _state.update {
                    it.copy(fullTree = tree.entries, isLoadingTree = false, isLoading = false)
                }
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(isLoadingTree = false, isLoading = false) }
                throw cancelled
            } catch (_: Exception) {
                // Marker string — rendered with real copy and retry by the shared viewer.
                _state.update { it.copy(isLoadingTree = false, isLoading = false, error = "extract_failed") }
            }
        }
    }

    override fun openFile(entry: GitHubApi.ContentEntry) {
        val extractedRoot = root ?: return
        if (fileJob?.isActive == true && _state.value.viewingFile?.path == entry.path) return
        val request = ++fileRequest
        fileJob?.cancel()
        _state.update { it.copy(isLoading = true, viewingFile = entry, error = null, fileContent = null) }
        fileJob = viewModelScope.launch {
            try {
                val text = readOfflineText(extractedRoot, entry.path)
                currentCoroutineContext().ensureActive()
                if (request == fileRequest) {
                    _state.update {
                        it.copy(isLoading = false, fileContent = text, error = if (text == null) "unpreviewable" else null)
                    }
                }
            } catch (cancelled: CancellationException) {
                if (request == fileRequest) _state.update { it.copy(isLoading = false) }
                throw cancelled
            } catch (_: Exception) {
                if (request == fileRequest) {
                    _state.update { it.copy(isLoading = false, error = "unpreviewable") }
                }
            }
        }
    }
}

/**
 * Navigation destination wrapping the shared [FullScreenFileViewer] with the
 * offline [OfflineCodeViewModel] — full-screen, file-tree equipped, offline.
 */
@Composable
fun OfflineCodeScreen(
    onBack: () -> Unit,
    vm: OfflineCodeViewModel = hiltViewModel(),
) {
    FullScreenFileViewer(vm = vm, onDismiss = onBack)
}
