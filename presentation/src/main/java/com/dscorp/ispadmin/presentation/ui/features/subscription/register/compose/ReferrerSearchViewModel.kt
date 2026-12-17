package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ReferrerSearchState {
    /** Fewer than 3 letters typed. */
    data object Idle : ReferrerSearchState
    data object Loading : ReferrerSearchState
    data class Results(val referrers: List<ReferrerOption>) : ReferrerSearchState
    data object Empty : ReferrerSearchState
    data object Error : ReferrerSearchState
}

data class ReferrerSearchUiState(
    val query: String = "",
    val search: ReferrerSearchState = ReferrerSearchState.Idle,
)

/** «¿Quién lo refirió?» sheet: searches customers by name, DNI or phone. */
class ReferrerSearchViewModel(
    private val gateway: AcquisitionChannelGateway,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReferrerSearchUiState())
    val uiState: StateFlow<ReferrerSearchUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null

    fun onQueryChanged(query: String) {
        _uiState.update { it.copy(query = query) }
        search(debounce = true)
    }

    fun retry() = search(debounce = false)

    fun reset() {
        searchJob?.cancel()
        _uiState.value = ReferrerSearchUiState()
    }

    private fun search(debounce: Boolean) {
        searchJob?.cancel()
        val query = _uiState.value.query.trim()
        if (query.length < MIN_LETTERS) {
            _uiState.update { it.copy(search = ReferrerSearchState.Idle) }
            return
        }
        searchJob = viewModelScope.launch(mainImmediate) {
            if (debounce) delay(TYPING_PAUSE_MS)
            _uiState.update { it.copy(search = ReferrerSearchState.Loading) }
            val next = try {
                val found = gateway.searchReferrers(query)
                if (found.isEmpty()) ReferrerSearchState.Empty else ReferrerSearchState.Results(found)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ReferrerSearchState.Error
            }
            _uiState.update { it.copy(search = next) }
        }
    }

    private companion object {
        const val MIN_LETTERS = 3
        const val TYPING_PAUSE_MS = 300L
    }
}
