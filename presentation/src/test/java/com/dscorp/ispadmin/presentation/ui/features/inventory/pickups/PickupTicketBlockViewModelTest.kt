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
class PickupTicketBlockViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun blockOnlyForPickupTickets() {
        assertTrue(isPickupTicket("INVENTORY", "Recojo de equipo"))
        assertTrue(isPickupTicket("inventory", "  RECOJO  de  Equipo "))
        assertFalse(isPickupTicket(null, "Recojo de equipo"))
        assertFalse(isPickupTicket("APP", "Recojo de equipo"))
        assertFalse(isPickupTicket("INVENTORY", "Cambio de ONU"))
    }

    @Test
    fun readyWithTheUnitsToCollect() = runTest(dispatcher) {
        coEvery { inventory.getPickupTicket(3415) } returns InventoryResult.Success(ticket())
        val viewModel = PickupTicketBlockViewModel(3415, inventory, dispatcher)
        viewModel.load()
        advanceUntilIdle()
        assertEquals(PickupBlockState.Ready(ticket()), viewModel.uiState.value)
    }

    @Test
    fun forbiddenNotFoundAndModuleOffHideTheBlockWithoutBreakingTheTicket() = runTest(dispatcher) {
        for (answer in listOf(InventoryResult.Failure("Este recojo está asignado a otro técnico.", 403), InventoryResult.Failure("no existe", 404), InventoryResult.ModuleOff)) {
            coEvery { inventory.getPickupTicket(3415) } returns answer
            val viewModel = PickupTicketBlockViewModel(3415, inventory, dispatcher)
            viewModel.load()
            advanceUntilIdle()
            assertEquals(PickupBlockState.Hidden, viewModel.uiState.value)
        }
    }

    @Test
    fun networkFailureShowsAQuietLineThatRetries() = runTest(dispatcher) {
        coEvery { inventory.getPickupTicket(3415) } returns InventoryResult.Failure("sin red", null)
        val viewModel = PickupTicketBlockViewModel(3415, inventory, dispatcher)
        viewModel.load()
        advanceUntilIdle()
        assertEquals(PickupBlockState.Unavailable(PICKUP_BLOCK_ERROR), viewModel.uiState.value)
        coEvery { inventory.getPickupTicket(3415) } returns InventoryResult.Success(ticket())
        viewModel.load()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is PickupBlockState.Ready)
    }
}
