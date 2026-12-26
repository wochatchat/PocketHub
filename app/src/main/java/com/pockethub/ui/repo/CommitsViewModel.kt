package com.pockethub.ui.repo

import androidx.lifecycle.ViewModel
import com.pockethub.util.userMessage
import androidx.lifecycle.viewModelScope
import com.pockethub.data.remote.GitHubApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CommitsViewModel @Inject constructor(
    private val issueReporter: com.pockethub.data.reporting.IssueReporter,
    private val api: GitHubApi,
) : ViewModel() {

    private val _commits = MutableStateFlow<List<GitHubApi.Commit>>(emptyList())
    val commits: StateFlow<List<GitHubApi.Commit>> = _commits

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private var currentPage = 1
    private var canLoadMore = true
    private var loadedOwner: String? = null
    private var loadedRepo: String? = null
    /** Branch/SHA the current commit list was fetched for (null = default branch). */
    private var loadedRef: String? = null
    private var loadJob: Job? = null
    private var loadRequestId = 0

    private var loadInFlight = false

    fun loadCommits(owner: String, repo: String, ref: String? = null) {
        val sameTarget = loadedOwner == owner && loadedRepo == repo && loadedRef == ref
        if (sameTarget && (loadInFlight || _commits.value.isNotEmpty())) return
        loadedOwner = owner
        loadedRepo = repo
        loadedRef = ref
        currentPage = 1
        canLoadMore = true
        fetchCommits(owner, repo, page = 1, append = false, ref = ref)
    }

    fun loadMore(owner: String, repo: String) {
        if (!canLoadMore || loadInFlight) return
        val page = currentPage + 1
        fetchCommits(owner, repo, page = page, append = true, ref = loadedRef)
    }

    fun refresh(owner: String, repo: String, ref: String? = null) {
        loadedOwner = owner
        loadedRepo = repo
        loadedRef = ref
        currentPage = 1
        canLoadMore = true
        fetchCommits(owner, repo, page = 1, append = false, ref = ref)
    }

    private fun fetchCommits(
        owner: String,
        repo: String,
        page: Int,
        append: Boolean,
        ref: String? = null,
    ) {
        if (!append) loadJob?.cancel()
        val requestId = ++loadRequestId
        loadInFlight = true
        val job = viewModelScope.launch {
            _isLoading.update { true }
            _error.update { null }
            try {
                val result = api.getCommits(owner, repo, page = page, perPage = 30, sha = ref)
                if (requestId != loadRequestId) return@launch
                _commits.update { current ->
                    if (!append) {
                        result
                    } else {
                        val existingShas = current.asSequence().map { it.sha }.toHashSet()
                        current + result.filter { existingShas.add(it.sha) }
                    }
                }
                currentPage = page
                canLoadMore = result.size >= 30
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != loadRequestId) return@launch
                issueReporter.reportError("Commits", "fetchCommits", e)
                _error.update { e.userMessage("Failed to load commits") }
                if (!append) _commits.update { emptyList() }
            } finally {
                if (requestId == loadRequestId) {
                    loadInFlight = false
                    _isLoading.update { false }
                }
            }
        }
        loadJob = job
    }
}
