package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.FieldReportInput
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The Core trims the note, requires at least one character and keeps the first 500. */
const val PICKUP_NOTE_MAX = 500
const val PICKUP_NOTE_REQUIRED = "Escribe el motivo."

data class PickupNoteUiState(
    val note: String = "",
    val sending: Boolean = false,
    val sendError: String? = null,
    val moduleOff: Boolean = false,
    /** The note went through: the field is locked and the confirmation shows. */
    val sent: Boolean = false,
) {
    val valid: Boolean get() = note.trim().isNotEmpty()
    val canSend: Boolean get() = valid && !sending && !sent
}

/** «No se pudo recoger»: a note-only field report (no units). It is a report; the ticket stays open. */
class PickupNoteViewModel(
    private val ticketId: Int,
    private val inventory: InventoryRepository,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val state = MutableStateFlow(PickupNoteUiState())
    val uiState: StateFlow<PickupNoteUiState> = state

    fun setNote(raw: String) = state.update { if (it.sent || it.sending) it else it.copy(note = raw.take(PICKUP_NOTE_MAX), sendError = null) }

    /** Sends the note; also «Reintentar». Ignored while sending and after success. */
    fun send() {
        val current = state.value
        if (!current.canSend) return
        val note = current.note.trim()
        state.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch(mainImmediate) {
            when (val result = inventory.fieldReport(ticketId, FieldReportInput(items = emptyList(), note = note))) {
                is InventoryResult.Success -> state.update { it.copy(sent = true) }
                InventoryResult.ModuleOff -> state.update { it.copy(sending = false, moduleOff = true) }
                is InventoryResult.Failure -> state.update { it.copy(sending = false, sendError = result.message) }
            }
        }
    }
}
