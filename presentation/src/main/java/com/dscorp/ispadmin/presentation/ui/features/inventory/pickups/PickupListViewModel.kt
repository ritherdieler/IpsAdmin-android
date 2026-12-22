package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PickupListUiState(
    val mode: PickupListMode,
    val loading: Boolean = false,
    val error: String? = null,
    val moduleOff: Boolean = false,
    /** Null until the first load succeeds. */
    val groups: List<PickupGroup>? = null,
)

/** «Mis recojos» / «Sin asignar» (ruling A5): which one opens depends on the notification scope and the user's role. */
class PickupListViewModel(
    scope: ReminderScope?,
    private val role: UserType?,
    private val userId: Int?,
    private val inventory: InventoryRepository,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val mode = pickupListMode(scope, role)
    private val state = MutableStateFlow(PickupListUiState(mode))
    val uiState: StateFlow<PickupListUiState> = state

    private var running: Job? = null

    /** Reloads; ignored while another load runs. The list already shown stays when a reload fails. */
    fun refresh() {
        if (running?.isActive == true) return
        running = viewModelScope.launch(mainImmediate) {
            state.update { it.copy(loading = true, error = null, moduleOff = false) }
            when (val result = inventory.getPickups()) {
                is InventoryResult.Success -> {
                    val rows = pickupRowsFor(mode, role, userId, result.data.items)
                    state.update { it.copy(loading = false, groups = groupPickups(rows)) }
                }
                InventoryResult.ModuleOff -> state.update { it.copy(loading = false, moduleOff = true, groups = null) }
                is InventoryResult.Failure -> state.update { it.copy(loading = false, error = result.message) }
            }
        }
    }
}
