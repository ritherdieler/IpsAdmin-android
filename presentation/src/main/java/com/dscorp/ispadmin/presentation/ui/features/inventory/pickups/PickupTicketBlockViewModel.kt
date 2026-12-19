package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val PICKUP_BLOCK_ERROR = "No se pudieron cargar los equipos a traer."

/** What the pickup block of a ticket shows. [Hidden] draws nothing: the ticket screen looks as it did before the warehouse. */
sealed interface PickupBlockState {
    data object Loading : PickupBlockState
    data object Hidden : PickupBlockState
    data class Ready(val ticket: PickupTicket) : PickupBlockState
    /** A network or server failure: a quiet line with «Reintentar». */
    data class Unavailable(val message: String) : PickupBlockState
}

/**
 * Loads the units to collect for a pickup ticket. 403 (assigned to someone else or unassigned), 404 and a switched-off
 * module hide the block; nothing here can fail the ticket detail around it.
 */
class PickupTicketBlockViewModel(
    private val ticketId: Int,
    private val inventory: InventoryRepository,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val state = MutableStateFlow<PickupBlockState>(PickupBlockState.Loading)
    val uiState: StateFlow<PickupBlockState> = state

    private var loading = false

    fun load() {
        if (loading) return
        loading = true
        viewModelScope.launch(mainImmediate) {
            try {
                state.update { if (it is PickupBlockState.Ready) it else PickupBlockState.Loading }
                val result = inventory.getPickupTicket(ticketId)
                state.value = when (result) {
                    is InventoryResult.Success -> PickupBlockState.Ready(result.data)
                    InventoryResult.ModuleOff -> PickupBlockState.Hidden
                    is InventoryResult.Failure ->
                        if (result.code == 403 || result.code == 404) PickupBlockState.Hidden else PickupBlockState.Unavailable(PICKUP_BLOCK_ERROR)
                }
            } finally {
                loading = false
            }
        }
    }
}
