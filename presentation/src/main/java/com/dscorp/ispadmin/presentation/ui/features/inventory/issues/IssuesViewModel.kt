package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.model.InstallationOrderDto
import com.dscorp.ispadmin.data.model.InstallationOrderStatus
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.presentation.ui.features.home.FieldGateway
import com.dscorp.ispadmin.presentation.ui.features.subscriptiondetail.ficha.FICHA_ZONE
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val ORDERS_LOAD_ERROR = "No se pudieron cargar tus instalaciones. Revisa tu conexión y vuelve a intentar."

data class IssuesUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val moduleOff: Boolean = false,
    val groups: IssueGroups? = null,
    /** Some issue details failed: their cards show the summary only. */
    val partial: Boolean = false,
    val filter: IssuesFilter = IssuesFilter.TODAY,
) {
    val visible: List<IssueCard> get() = groups?.get(filter).orEmpty()
}

/** «Pedidos»: my open installation orders joined with their issue, plus the ticket-based issues. */
class IssuesViewModel(
    private val inventory: InventoryRepository,
    private val field: FieldGateway,
    private val mainImmediate: CoroutineDispatcher,
    private val now: () -> Instant,
) : ViewModel() {
    private val state = MutableStateFlow(IssuesUiState())
    val uiState: StateFlow<IssuesUiState> = state

    private var running: Job? = null

    /** Reloads; ignored while another load is running. Data already shown stays if the reload fails. */
    fun refresh() {
        if (running?.isActive == true) return
        running = viewModelScope.launch(mainImmediate) {
            state.update { it.copy(loading = true, error = null, moduleOff = false) }
            try {
                val next = fetch(state.value)
                state.update { next }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update { it.copy(loading = false, error = ORDERS_LOAD_ERROR) }
            }
        }
    }

    fun select(filter: IssuesFilter) = state.update { it.copy(filter = filter) }

    private suspend fun fetch(current: IssuesUiState): IssuesUiState {
        val summaries = when (val result = inventory.getIssues()) {
            is InventoryResult.Success -> result.data
            InventoryResult.ModuleOff -> return current.copy(loading = false, moduleOff = true, groups = null)
            is InventoryResult.Failure -> return current.copy(loading = false, error = result.message)
        }
        val active = summaries.filter { it.status in ACTIVE_ISSUE_STATUSES }
        val details = mutableMapOf<Long, Issue>()
        var failedDetails = 0
        val fetched = coroutineScope { active.map { async { inventory.getIssue(it.id) } }.map { it.await() } }
        for (result in fetched) {
            when (result) {
                is InventoryResult.Success -> details[result.data.id] = result.data
                InventoryResult.ModuleOff -> return current.copy(loading = false, moduleOff = true, groups = null)
                is InventoryResult.Failure -> failedDetails++
            }
        }
        val user = field.currentUser()
        val orders = field.technicianOrders(user?.id ?: return current.copy(loading = false, error = ORDERS_LOAD_ERROR))
            .filter { it.isMineAndOpen(user.id) }
        val today = LocalDate.ofInstant(now(), FICHA_ZONE)
        return current.copy(loading = false, error = null, moduleOff = false, partial = failedDetails > 0,
            groups = IssuesModel.build(orders, summaries, details, today, incomplete = failedDetails > 0))
    }

    private fun InstallationOrderDto.isMineAndOpen(userId: Int?) =
        technician?.id == userId && status in OPEN_ORDERS

    private companion object {
        val OPEN_ORDERS = setOf(InstallationOrderStatus.SOLICITADO, InstallationOrderStatus.EN_CURSO)
    }
}
