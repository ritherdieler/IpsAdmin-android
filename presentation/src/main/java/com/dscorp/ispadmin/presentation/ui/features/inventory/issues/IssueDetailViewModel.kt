package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IssueDetailUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val moduleOff: Boolean = false,
    val issue: Issue? = null,
)

/** Read-only view of one issue: lines with ordered and delivered quantities, serials once delivered, status. */
class IssueDetailViewModel(
    private val issueId: Long,
    private val inventory: InventoryRepository,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val state = MutableStateFlow(IssueDetailUiState())
    val uiState: StateFlow<IssueDetailUiState> = state

    fun load() {
        if (state.value.issue == null && !state.value.loading) refresh()
    }

    fun refresh() {
        viewModelScope.launch(mainImmediate) {
            state.update { it.copy(loading = true, error = null, moduleOff = false) }
            val next = when (val result = inventory.getIssue(issueId)) {
                is InventoryResult.Success -> IssueDetailUiState(issue = result.data)
                InventoryResult.ModuleOff -> IssueDetailUiState(moduleOff = true)
                is InventoryResult.Failure -> IssueDetailUiState(error = result.message)
            }
            state.value = next
        }
    }
}
