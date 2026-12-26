package com.pockethub.ui.trendshift

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.data.remote.feed.TrendshiftRepository
import com.pockethub.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** UI state for the Trendshift repo page (page A). */
data class TrendshiftRepoUiState(
    val loading: Boolean = true,
    val detail: TrendshiftRepoDetail? = null,
    val error: String? = null,
)

@HiltViewModel
class TrendshiftRepoViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repo: TrendshiftRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TrendshiftRepoUiState())
    val state: StateFlow<TrendshiftRepoUiState> = _state.asStateFlow()

    init {
        // "You might also like" navigates to this same route with launchSingleTop,
        // so the top back stack entry's argument is swapped in place and this
        // ViewModel survives. Observe the argument so the new id reloads.
        savedStateHandle.getStateFlow("repoId", 0)
            .drop(1)
            .onEach { load() }
            .launchIn(viewModelScope)
        load()
    }

    fun load() {
        // Read live: the argument can change under us (see init).
        val id = savedStateHandle.get<Int>("repoId") ?: 0
        if (id <= 0) {
            _state.update { it.copy(loading = false, error = "Invalid repository id") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, detail = null) }
            try {
                val detail = repo.repository(id)
                _state.update {
                    it.copy(
                        loading = false,
                        detail = detail,
                        error = if (detail == null) "Failed to load repository" else null,
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(loading = false, error = e.userMessage("Failed to load repository.")) }
            }
        }
    }
}
