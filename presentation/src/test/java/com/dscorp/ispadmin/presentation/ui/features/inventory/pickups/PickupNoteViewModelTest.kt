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
class PickupNoteViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun noteOnlyReportSendsNote() = runTest(dispatcher) {
        val sent = slot<FieldReportInput>()
        coEvery { inventory.fieldReport(3415, capture(sent)) } returns InventoryResult.Success(ticket())
        val viewModel = PickupNoteViewModel(3415, inventory, dispatcher)
        viewModel.setNote("  Nadie en casa  ")
        viewModel.send()
        advanceUntilIdle()

        assertEquals(emptyList<RetiredReport>(), sent.captured.items)
        assertEquals("Nadie en casa", sent.captured.note)
        assertTrue(viewModel.uiState.value.sent)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 1) { inventory.fieldReport(3415, any()) }
    }

    @Test
    fun noteRequired() = runTest(dispatcher) {
        val viewModel = PickupNoteViewModel(3415, inventory, dispatcher)
        viewModel.setNote("   ")
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 0) { inventory.fieldReport(any(), any()) }
        viewModel.setNote("x".repeat(600))
        assertEquals(PICKUP_NOTE_MAX, viewModel.uiState.value.note.length)
    }

    @Test
    fun failureKeepsNoteAndRetrySendsOnce() = runTest(dispatcher) {
        coEvery { inventory.fieldReport(3415, any()) } returnsMany listOf(InventoryResult.Failure("Sin conexión", null), InventoryResult.Success(ticket()))
        val viewModel = PickupNoteViewModel(3415, inventory, dispatcher)
        viewModel.setNote("Cliente se mudó")
        viewModel.send()
        advanceUntilIdle()
        assertEquals("Sin conexión", viewModel.uiState.value.sendError)
        assertEquals("Cliente se mudó", viewModel.uiState.value.note)
        viewModel.send()
        viewModel.send()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.sent)
        coVerify(exactly = 2) { inventory.fieldReport(3415, any()) }
    }
}
