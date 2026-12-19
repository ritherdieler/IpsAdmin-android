package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import com.dscorp.ispadmin.data.model.InstallationOrderStatus
import com.dscorp.ispadmin.data.model.UserDto
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import com.dscorp.ispadmin.presentation.ui.features.home.FieldGateway
import com.dscorp.ispadmin.presentation.ui.features.home.LIMA
import com.dscorp.ispadmin.presentation.ui.features.home.NOW
import com.dscorp.ispadmin.presentation.ui.features.home.order
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IssuesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()
    private val field = mockk<FieldGateway>()
    private val tech = User(id = 7, name = "Marco", lastName = "Salinas", type = User.UserType.TECHNICIAN)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { field.currentUser() } returns tech
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = IssuesViewModel(inventory, field, dispatcher) { NOW.atZone(LIMA).toInstant() }

    private fun line(name: String, qty: String, unit: ArticleUnit = ArticleUnit.UNIT, tracking: Tracking = Tracking.QUANTITY) = IssueLine(
        id = 1, articleId = 1, articleName = name, tracking = tracking, unit = unit, requestedQty = BigDecimal(qty), deliveredQty = null,
        itemId = null, identifier = null, reportedInstalledQty = null, reportedReturnedQty = null, installedQty = null, returnedQty = null,
    )

    private fun summary(id: Long, status: IssueStatus, customer: String = "Ana Perez") = IssueSummary(
        id = id, code = "S-%04d".format(id), status = status, origin = "Instalación", customerName = customer, placeName = null,
        technicianName = null, requestedAt = null, deliveredAt = null, lineCount = 2, overdueDays = null,
    )

    private fun issue(id: Long, status: IssueStatus, orderId: Int? = null, ticketId: Int? = null, vararg lines: IssueLine) = Issue(
        id = id, code = "S-%04d".format(id), status = status, origin = if (ticketId != null) "Cambio de ONU" else "Instalación",
        installationOrderId = orderId, assistanceTicketId = ticketId, customerName = "ANA PEREZ", placeName = "Las Colinas", technicianUserId = 7,
        technicianName = null, requestedByName = null, requestedAt = null, deliveredByName = null, deliveredAt = null, rejectReason = null,
        lines = lines.toList(), reportedAt = null, settledByName = null, settledAt = null, retired = emptyList(),
        reportedRetiredNoneNote = null, retiredNoneNote = null,
    )

    private fun mine(id: Int, scheduled: java.time.LocalDateTime? = NOW, status: InstallationOrderStatus = InstallationOrderStatus.EN_CURSO) =
        order(id, status = status, technician = UserDto(id = 7), scheduled = scheduled, first = "LUCIA", last = "TORRES VELA", address = "Av. Grau 512")

    @Test
    fun groupsByStatus() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(
            listOf(
                summary(1, IssueStatus.DELIVERED), summary(2, IssueStatus.REQUESTED), summary(3, IssueStatus.SETTLED),
                summary(4, IssueStatus.DELIVERED), summary(5, IssueStatus.REJECTED),
            ),
        )
        coEvery { inventory.getIssue(1) } returns InventoryResult.Success(
            issue(1, IssueStatus.DELIVERED, 1209, null, line("ONU", "1"), line("Cable drop", "150", ArticleUnit.METER), line("Conectores", "4")),
        )
        coEvery { inventory.getIssue(2) } returns InventoryResult.Success(issue(2, IssueStatus.REQUESTED, 1213, null, line("ONU", "1")))
        coEvery { inventory.getIssue(4) } returns InventoryResult.Success(issue(4, IssueStatus.DELIVERED, null, 3612, line("ONU", "1")))
        coEvery { field.technicianOrders(7) } returns listOf(
            mine(1209),
            mine(1213),
            mine(1216, scheduled = NOW.plusHours(6)),
            mine(1300, scheduled = NOW.plusDays(2)),
            order(1400, technician = UserDto(id = 99), scheduled = NOW),
            mine(1500, status = InstallationOrderStatus.CERRADO),
        )
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val groups = state.groups!!
        assertFalse(state.loading)
        // Today: my open orders up to today (1209, 1213, 1216) and the active ticket-based issue; the order two days ahead waits.
        assertEquals(listOf("OI-1209", "OI-1213", "OI-1216", "S-0004"), groups.today.map { it.code })
        assertEquals(listOf("OI-1209", "S-0004"), groups.toReport.map { it.code })
        assertEquals(listOf("S-0005", "S-0003"), groups.closed.map { it.code })
        val ready = groups.today.first()
        assertEquals("Lucia Torres Vela", ready.customer)
        assertEquals("Av. Grau 512 · 10:00 a. m.", ready.detail)
        assertEquals("ONU · Cable drop 150 m · Conectores ×4", ready.items)
        assertEquals(IssueStatus.DELIVERED, ready.status)
        assertTrue(ready.canPickUp)
        assertFalse(ready.canRequest)
        assertEquals(1L, ready.issueId)
        val waiting = groups.today[1]
        assertEquals("Esperando a secretaría", waiting.statusUi.label)
        assertFalse(waiting.canPickUp)
        val none = groups.today[2]
        assertNull(none.status)
        assertEquals("Sin pedido", none.statusUi.label)
        assertEquals("4:00 p. m.", none.detail.substringAfter(" · "))
        assertTrue(none.canRequest)
        assertEquals(1216, none.orderId)
        assertEquals("Cambio de ONU", groups.today.last().detail.substringAfter(" · "))
    }

    @Test
    fun rejectedIssueLeavesTheOrderWithoutRequest() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(listOf(summary(8, IssueStatus.REJECTED)))
        coEvery { field.technicianOrders(7) } returns listOf(mine(1209))
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        val groups = viewModel.uiState.value.groups!!
        assertTrue(groups.today.single().canRequest)
        assertEquals(listOf("S-0008"), groups.closed.map { it.code })
    }

    @Test
    fun everyStatusHasASpanishLabel() {
        IssueStatus.entries.forEach { assertTrue(it.name, issueStatusUi(it).label.isNotBlank()) }
        assertEquals("Listo para recoger", issueStatusUi(IssueStatus.DELIVERED).label)
    }

    @Test
    fun emptyState() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(emptyList())
        coEvery { field.technicianOrders(7) } returns emptyList()
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.groups!!.isEmpty)
        assertTrue(state.visible.isEmpty())
        assertNull(state.error)
        assertFalse(state.moduleOff)
    }

    @Test
    fun errorRetry() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Failure("Sin conexión. Revisa tu señal e inténtalo de nuevo.")
        val viewModel = viewModel()
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals("Sin conexión. Revisa tu señal e inténtalo de nuevo.", viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.groups)

        coEvery { inventory.getIssues() } returns InventoryResult.Success(emptyList())
        coEvery { field.technicianOrders(7) } returns listOf(mine(1216))
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertNotNull(viewModel.uiState.value.groups)
        assertEquals(1, viewModel.uiState.value.visible.size)
    }

    @Test
    fun ordersFailureShowsReadableError() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(emptyList())
        coEvery { field.technicianOrders(7) } throws IllegalStateException("HTTP 500")
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(ORDERS_LOAD_ERROR, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun moduleOffShowsNotice() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.ModuleOff
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.moduleOff)
        assertNull(viewModel.uiState.value.error)
        coVerify(exactly = 0) { field.technicianOrders(any()) }
    }

    @Test
    fun filterChangesWhatIsVisible() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(listOf(summary(3, IssueStatus.SETTLED)))
        coEvery { field.technicianOrders(7) } returns listOf(mine(1216))
        val viewModel = viewModel()
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(listOf("OI-1216"), viewModel.uiState.value.visible.map { it.code })

        viewModel.select(IssuesFilter.CLOSED)

        assertEquals(listOf("S-0003"), viewModel.uiState.value.visible.map { it.code })
    }

    @Test
    fun failedRefreshKeepsTheDataAndShowsTheError() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(emptyList())
        coEvery { field.technicianOrders(7) } returns listOf(mine(1216))
        val viewModel = viewModel()
        viewModel.refresh()
        advanceUntilIdle()

        coEvery { inventory.getIssues() } returns InventoryResult.Failure("Sin conexión.")
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals("Sin conexión.", viewModel.uiState.value.error)
        assertEquals(listOf("OI-1216"), viewModel.uiState.value.visible.map { it.code })
        assertFalse(viewModel.uiState.value.loading)
    }

    @Test
    fun overlappingRefreshesRunOnce() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(emptyList())
        coEvery { field.technicianOrders(7) } returns emptyList()
        val viewModel = viewModel()

        viewModel.refresh()
        viewModel.refresh()
        viewModel.refresh()
        advanceUntilIdle()

        coVerify(exactly = 1) { inventory.getIssues() }
        viewModel.refresh()
        advanceUntilIdle()
        coVerify(exactly = 2) { inventory.getIssues() }
    }

    @Test
    fun failedDetailDegradesOnlyThatCard() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(listOf(summary(1, IssueStatus.DELIVERED), summary(2, IssueStatus.REQUESTED)))
        coEvery { inventory.getIssue(1) } returns InventoryResult.Failure("Sin conexión.")
        coEvery { inventory.getIssue(2) } returns InventoryResult.Success(issue(2, IssueStatus.REQUESTED, 1213, null, line("ONU", "1")))
        coEvery { field.technicianOrders(7) } returns listOf(mine(1209), mine(1213))
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.error)
        assertTrue(state.partial)
        val groups = state.groups!!
        // The joined order keeps its issue; the order that could not be checked offers no new request.
        assertEquals("ONU", groups.today.first { it.code == "OI-1213" }.items)
        assertFalse(groups.today.first { it.code == "OI-1209" }.canRequest)
        // The failed issue still shows from its summary, without items.
        val degraded = groups.toReport.single()
        assertEquals("S-0001", degraded.code)
        assertEquals("2 artículos", degraded.items)
    }

    @Test
    fun degradedCardsKeepTheChipOfTheirStatus() = runTest(dispatcher) {
        coEvery { inventory.getIssues() } returns InventoryResult.Success(
            listOf(summary(1, IssueStatus.REQUESTED), summary(2, IssueStatus.REPORTED), summary(3, IssueStatus.DELIVERED)),
        )
        coEvery { inventory.getIssue(any()) } returns InventoryResult.Failure("Sin conexión.")
        coEvery { field.technicianOrders(7) } returns emptyList()
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        val groups = viewModel.uiState.value.groups!!
        assertEquals(listOf("S-0003", "S-0001"), groups.today.map { it.code })
        assertEquals(listOf("S-0003"), groups.toReport.map { it.code })
        assertEquals(listOf("S-0002"), groups.closed.map { it.code })
    }
}
