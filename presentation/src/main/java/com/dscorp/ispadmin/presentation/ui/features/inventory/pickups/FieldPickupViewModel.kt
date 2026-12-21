package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.FieldReportInput
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.domain.model.inventory.PickupRow
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.PickupUnit
import com.dscorp.ispadmin.domain.model.inventory.RetiredReport
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val FIELD_LOAD_ERROR = "No se pudo cargar el recojo. Revisa tu conexión y vuelve a intentar."
const val FIELD_FOOTER = "El equipo sigue figurando como prestado hasta que secretaría lo reciba en almacén. Llévalo hoy."
const val FIELD_SAVED_TEXT = "Recojo guardado: entrégalo en bodega; secretaría lo recibe y cierra el ticket."
const val FIELD_CLOSED = "Este recojo ya está cerrado."
const val FIELD_RESEND = "Ya registraste este recojo. Si lo guardas otra vez, reemplaza el informe anterior."
const val FIELD_NOT_MATCHING = "La serie no coincide con la del equipo a traer. Se informará tal como la escaneaste."

/** One unit to collect and what the technician says about it. A unit without [identifier] is not reported. */
data class PickupEntry(
    val unit: PickupUnit,
    val identifier: String = "",
    val condition: ItemCondition? = null,
    val withCharger: Boolean? = null,
) {
    val scanned: Boolean get() = identifier.isNotBlank()
    val matches: Boolean get() = scanned && unit.identifier?.let { normalizeIdentifier(it) == normalizeIdentifier(identifier) } == true
    val complete: Boolean get() = scanned && condition != null && withCharger != null
}

data class FieldPickupUiState(
    val loading: Boolean = false,
    val loadError: String? = null,
    val moduleOff: Boolean = false,
    val ticket: PickupTicket? = null,
    val entries: List<PickupEntry> = emptyList(),
    /** The unit being scanned (its item id) and whether the scanner starts on «Escribir la serie». */
    val scanning: Long? = null,
    val scanManual: Boolean = false,
    val sending: Boolean = false,
    val sendError: String? = null,
    /** The report went through: answers are locked and «Recojo guardado» shows. */
    val sent: Boolean = false,
    val savedAt: LocalDateTime? = null,
    val savedSummary: String = "",
    /** Units already reported by this technician and still not received at the warehouse (null while unknown or if it could not be read). */
    val withYou: List<PickupRow>? = null,
) {
    val closed: Boolean get() = ticket?.let { it.outcome != null || it.closedAt != null } == true
    val started: List<PickupEntry> get() = entries.filter { it.scanned }
    val canSend: Boolean get() = ticket != null && !closed && !sending && !sent && started.isNotEmpty() && started.all { it.complete }
}

/** «Registrar recojo»: scan each collected unit, say how it is and whether the charger came, send once. It never closes the ticket. */
class FieldPickupViewModel(
    private val ticketId: Int,
    /** The signed-in user: only their own assigned tickets count as «Contigo». */
    private val userId: Int?,
    private val inventory: InventoryRepository,
    private val mainImmediate: CoroutineDispatcher,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) : ViewModel() {
    private val state = MutableStateFlow(FieldPickupUiState())
    val uiState: StateFlow<FieldPickupUiState> = state

    fun load() {
        val current = state.value
        if (current.ticket == null && !current.loading) reload()
    }

    fun reload() {
        if (state.value.loading) return
        state.update { it.copy(loading = true, loadError = null, moduleOff = false) }
        viewModelScope.launch(mainImmediate) {
            state.value = when (val result = inventory.getPickupTicket(ticketId)) {
                is InventoryResult.Success -> FieldPickupUiState(ticket = result.data, entries = result.data.units.map { PickupEntry(it) })
                InventoryResult.ModuleOff -> FieldPickupUiState(moduleOff = true)
                is InventoryResult.Failure -> FieldPickupUiState(loadError = result.message.ifBlank { FIELD_LOAD_ERROR })
            }
        }
    }

    fun openScanner(itemId: Long, manual: Boolean = false) = edit { it.copy(scanning = itemId, scanManual = manual) }

    fun closeScanner() = state.update { it.copy(scanning = null) }

    /** A serial came from the camera or the keyboard. Any text is accepted: the Core does not check it against the units. */
    fun onSerial(raw: String) {
        val target = state.value.scanning ?: return
        val serial = normalizeIdentifier(raw)
        if (serial.isEmpty()) return
        state.update { current ->
            if (current.sent || current.sending) current
            else current.copy(scanning = null, sendError = null, entries = current.entries.map { if (it.unit.itemId == target) it.copy(identifier = serial) else it })
        }
    }

    fun clearSerial(itemId: Long) = update(itemId) { PickupEntry(it.unit) }

    fun setCondition(itemId: Long, condition: ItemCondition) = update(itemId) { it.copy(condition = condition) }

    fun setCharger(itemId: Long, withCharger: Boolean) = update(itemId) { it.copy(withCharger = withCharger) }

    private fun update(itemId: Long, change: (PickupEntry) -> PickupEntry) =
        edit { it.copy(entries = it.entries.map { entry -> if (entry.unit.itemId == itemId) change(entry) else entry }) }

    private fun edit(change: (FieldPickupUiState) -> FieldPickupUiState) = state.update {
        if (it.sent || it.sending) it else change(it).copy(sendError = null)
    }

    /** Sends the report; also «Reintentar». Ignored while one runs and after it went through, so a failure retries exactly once per tap. */
    fun send() {
        val current = state.value
        val ticket = current.ticket ?: return
        if (!current.canSend) return
        val items = current.started.map { RetiredReport(it.identifier, it.condition ?: return, it.withCharger) }
        val summary = current.started.joinToString("; ") { entry ->
            val kind = unitTitle(entry.unit).substringBefore(' ')
            val health = if (entry.condition == ItemCondition.DAMAGED) "dañado" else "en buen estado"
            "$kind ${entry.identifier} $health, ${if (entry.withCharger == true) "con cargador" else "sin cargador"}"
        }
        state.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch(mainImmediate) {
            when (val result = inventory.fieldReport(ticketId, FieldReportInput(items))) {
                // `sending` stays true on success: the answers are locked and a late tap cannot send twice.
                is InventoryResult.Success -> {
                    state.update {
                        it.copy(
                            sent = true,
                            ticket = result.data,
                            savedAt = result.data.fieldReport?.reportedAt ?: now(),
                            savedSummary = summary,
                        )
                    }
                    loadWithYou(ticket.technicianId)
                }
                InventoryResult.ModuleOff -> state.update { it.copy(sending = false, moduleOff = true) }
                is InventoryResult.Failure -> state.update { it.copy(sending = false, sendError = result.message) }
            }
        }
    }

    private suspend fun loadWithYou(technicianId: Int?) {
        val rows = (inventory.getPickups() as? InventoryResult.Success)?.data?.items ?: return
        // Only the signed-in user's own collected units are «Contigo» (a note-only report collected nothing);
        // a ticket without technician (or someone else's) lists nothing.
        val mine = if (technicianId == null || technicianId != userId) emptyList() else rows.filter { it.fieldReportHasUnits && it.technicianId == userId }
        state.update { it.copy(withYou = mine) }
    }
}
