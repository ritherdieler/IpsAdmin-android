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
class FieldPickupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun loaded(t: PickupTicket = ticket()): FieldPickupViewModel {
        coEvery { inventory.getPickupTicket(3415) } returns InventoryResult.Success(t)
        coEvery { inventory.getPickups() } returns InventoryResult.Success(PickupList(0, 0, emptyList()))
        val viewModel = FieldPickupViewModel(3415, 7, inventory, dispatcher) { LocalDateTime.of(2026, 12, 18, 11, 20) }
        viewModel.load()
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel
    }

    private fun FieldPickupViewModel.answer(item: Long, serial: String, condition: ItemCondition = ItemCondition.GOOD, charger: Boolean = true) {
        openScanner(item)
        onSerial(serial)
        setCondition(item, condition)
        setCharger(item, charger)
    }

    @Test
    fun fieldReportSendsScannedItems() = runTest(dispatcher) {
        val two = ticket(listOf(unit(1, "VSOL0031B9C4"), unit(2, "HWTC0001", "REPEATER")))
        val viewModel = loaded(two)
        val sent = slot<FieldReportInput>()
        coEvery { inventory.fieldReport(3415, capture(sent)) } returns InventoryResult.Success(two)

        viewModel.answer(1, " vsol0031 b9c4 ", ItemCondition.DAMAGED, false)
        assertTrue(viewModel.uiState.value.entries[0].matches)
        viewModel.send()
        advanceUntilIdle()

        assertEquals(listOf(RetiredReport("VSOL0031B9C4", ItemCondition.DAMAGED, false)), sent.captured.items)
        assertTrue(viewModel.uiState.value.sent)
    }

    @Test
    fun otherSerialIsAllowedButNotMatching() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.answer(1, "OTRA123")
        assertFalse(viewModel.uiState.value.entries[0].matches)
        assertTrue(viewModel.uiState.value.canSend)
    }

    @Test
    fun cannotSendWithoutScanOrWithHalfAnsweredUnit() = runTest(dispatcher) {
        val viewModel = loaded()
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.openScanner(1)
        viewModel.onSerial("VSOL0031B9C4")
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 0) { inventory.fieldReport(any(), any()) }
    }

    @Test
    fun fieldReportDoesNotCloseTicket() = runTest(dispatcher) {
        val viewModel = loaded()
        coEvery { inventory.fieldReport(3415, any()) } returns InventoryResult.Success(ticket())
        viewModel.answer(1, "VSOL0031B9C4")
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.sent)
        assertEquals("ASSIGNED", state.ticket?.ticketStatus)
        assertNull(state.ticket?.outcome)
        coVerify(exactly = 1) { inventory.fieldReport(3415, any()) }
        coVerify(exactly = 1) { inventory.getPickupTicket(3415) }
        // Nothing else of the warehouse is written: only the field report went out.
        coVerify(exactly = 1) { inventory.getPickups() } // read-only, for the «Por entregar» list
        io.mockk.confirmVerified(inventory)
    }

    @Test
    fun retryAfterNetworkErrorSendsOnce() = runTest(dispatcher) {
        val viewModel = loaded()
        coEvery { inventory.fieldReport(3415, any()) } returnsMany listOf(InventoryResult.Failure("Sin conexión", null), InventoryResult.Success(ticket()))
        viewModel.answer(1, "VSOL0031B9C4")
        viewModel.send()
        advanceUntilIdle()
        assertEquals("Sin conexión", viewModel.uiState.value.sendError)
        assertEquals(1, viewModel.uiState.value.started.size)
        assertFalse(viewModel.uiState.value.sent)

        viewModel.send()
        viewModel.send() // a second tap while sending is ignored
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.sent)
        viewModel.send() // and nothing goes out after success
        advanceUntilIdle()
        coVerify(exactly = 2) { inventory.fieldReport(3415, any()) }
    }

    @Test
    fun coreMessageIsShownVerbatim() = runTest(dispatcher) {
        val viewModel = loaded()
        coEvery { inventory.fieldReport(3415, any()) } returns InventoryResult.Failure("Este recojo ya está cerrado.", 409)
        viewModel.answer(1, "VSOL0031B9C4")
        viewModel.send()
        advanceUntilIdle()
        assertEquals("Este recojo ya está cerrado.", viewModel.uiState.value.sendError)
    }

    @Test
    fun moduleOffOnLoad() = runTest(dispatcher) {
        coEvery { inventory.getPickupTicket(3415) } returns InventoryResult.ModuleOff
        val viewModel = FieldPickupViewModel(3415, 7, inventory, dispatcher)
        viewModel.load()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.moduleOff)
    }

    @Test
    fun onlyTheSignedInUsersTicketListsUnitsWithYou() = runTest(dispatcher) {
        val rows = listOf(row(1, 10, 5, technicianId = 7, reported = true), row(2, 20, 5, technicianId = 8, reported = true), row(3, 30, 5, technicianId = null, reported = true))
        coEvery { inventory.getPickups() } returns InventoryResult.Success(PickupList(3, 0, rows))
        coEvery { inventory.fieldReport(3415, any()) } returns InventoryResult.Success(ticket())

        val own = loaded(ticket(technicianId = 7))
        coEvery { inventory.getPickups() } returns InventoryResult.Success(PickupList(3, 0, rows))
        own.answer(1, "VSOL0031B9C4")
        own.send()
        advanceUntilIdle()
        assertEquals(listOf(1L), own.uiState.value.withYou?.map { it.itemId })

        val unassigned = loaded(ticket(technicianId = null))
        coEvery { inventory.getPickups() } returns InventoryResult.Success(PickupList(3, 0, rows))
        unassigned.answer(1, "VSOL0031B9C4")
        unassigned.send()
        advanceUntilIdle()
        assertEquals(emptyList<PickupRow>(), unassigned.uiState.value.withYou)
    }

    @Test
    fun aNoteOnlyReportIsNotWithYou() = runTest(dispatcher) {
        val rows = listOf(row(1, 10, 5, technicianId = 7, reported = true), row(2, 20, 5, technicianId = 7, noteOnly = true))
        coEvery { inventory.fieldReport(3415, any()) } returns InventoryResult.Success(ticket())

        val viewModel = loaded(ticket(technicianId = 7))
        coEvery { inventory.getPickups() } returns InventoryResult.Success(PickupList(2, 0, rows))
        viewModel.answer(1, "VSOL0031B9C4")
        viewModel.send()
        advanceUntilIdle()

        assertEquals(listOf(1L), viewModel.uiState.value.withYou?.map { it.itemId })
    }
}
