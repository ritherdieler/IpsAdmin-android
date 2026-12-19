package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.domain.model.inventory.FieldReport
import com.dscorp.ispadmin.domain.model.inventory.FieldReportInput
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.domain.model.inventory.PickupList
import com.dscorp.ispadmin.domain.model.inventory.PickupRow
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.PickupUnit
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import com.dscorp.ispadmin.domain.model.inventory.RetiredReport
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import java.time.LocalDate
import java.time.LocalDateTime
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PickupListViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun list(vararg rows: PickupRow) = InventoryResult.Success(PickupList(rows.size, 0, rows.toList()))

    @Test
    fun listOrderedByDays() = runTest(dispatcher) {
        coEvery { inventory.getPickups() } returns list(
            row(1, 10, 12, customer = "Ana"), row(2, 20, 45, customer = "Beto"), row(3, 20, 31, customer = "Beto"), row(4, 30, null, customer = "Zoe"), row(5, 40, 90, customer = "Cleo"),
        )
        val viewModel = PickupListViewModel(null, UserType.TECHNICIAN, 7, inventory, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        val groups = viewModel.uiState.value.groups.orEmpty()
        assertEquals(listOf(40, 20, 10, 30), groups.map { it.ticketId })
        assertEquals(45, groups[1].days)
        assertEquals(2, groups[1].articles.size)
    }

    @Test
    fun scopeFromNotification() = runTest(dispatcher) {
        assertEquals(PickupListMode.UNASSIGNED, pickupListMode(ReminderScope.ALL, UserType.ADMIN))
        assertEquals(PickupListMode.UNASSIGNED, pickupListMode(ReminderScope.ALL, UserType.SECRETARY))
        assertEquals(PickupListMode.MINE, pickupListMode(ReminderScope.ALL, UserType.TECHNICIAN))
        assertEquals(PickupListMode.MINE, pickupListMode(ReminderScope.OWN, UserType.ADMIN))
        assertEquals(PickupListMode.MINE, pickupListMode(null, UserType.TECHNICIAN))
        assertEquals("Mis recojos", PickupListMode.MINE.title)
        assertEquals("Sin asignar", PickupListMode.UNASSIGNED.title)
        assertEquals("No tienes recojos asignados", PickupListMode.MINE.emptyTitle)

        coEvery { inventory.getPickups() } returns list(row(1, 10, 5, technicianId = null), row(2, 20, 6, technicianId = 7), row(3, 30, 7, technicianId = 8))
        val unassigned = PickupListViewModel(ReminderScope.ALL, UserType.SECRETARY, 3, inventory, dispatcher)
        unassigned.refresh()
        val own = PickupListViewModel(ReminderScope.OWN, UserType.ADMIN, 7, inventory, dispatcher)
        own.refresh()
        val technicianAll = PickupListViewModel(ReminderScope.ALL, UserType.TECHNICIAN, 7, inventory, dispatcher)
        technicianAll.refresh()
        advanceUntilIdle()

        assertEquals(PickupListMode.UNASSIGNED, unassigned.uiState.value.mode)
        assertEquals(listOf(10), unassigned.uiState.value.groups?.map { it.ticketId })
        assertEquals(listOf(20), own.uiState.value.groups?.map { it.ticketId })
        assertEquals(PickupListMode.MINE, technicianAll.uiState.value.mode)
        assertEquals(3, technicianAll.uiState.value.groups?.size)
    }

    @Test
    fun failureKeepsTheListAndModuleOffClearsIt() = runTest(dispatcher) {
        coEvery { inventory.getPickups() } returns list(row(1, 10, 5))
        val viewModel = PickupListViewModel(null, UserType.TECHNICIAN, 7, inventory, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        coEvery { inventory.getPickups() } returns InventoryResult.Failure("Sin conexión", null)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.groups?.size)
        assertEquals("Sin conexión", viewModel.uiState.value.error)
        coEvery { inventory.getPickups() } returns InventoryResult.ModuleOff
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.moduleOff)
        assertNull(viewModel.uiState.value.groups)
    }
}
