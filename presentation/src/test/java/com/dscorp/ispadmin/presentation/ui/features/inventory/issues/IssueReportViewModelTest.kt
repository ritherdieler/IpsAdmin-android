package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import com.dscorp.ispadmin.data.repository.INVENTORY_NO_CONNECTION_MESSAGE
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueReport
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class IssueReportViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun line(id: Long, articleId: Long, name: String, tracking: Tracking, unit: ArticleUnit, delivered: String, identifier: String? = null) = IssueLine(
        id = id, articleId = articleId, articleName = name, tracking = tracking, unit = unit, requestedQty = BigDecimal(delivered), deliveredQty = BigDecimal(delivered),
        itemId = identifier?.let { id * 10 }, identifier = identifier, reportedInstalledQty = null, reportedReturnedQty = null, installedQty = null, returnedQty = null,
    )

    private val onu = line(1, 1, "ONU", Tracking.SERIAL, ArticleUnit.UNIT, "1", "HWTC1531C0B6")
    private val router = line(2, 2, "Router", Tracking.SERIAL, ArticleUnit.UNIT, "1", "2231475001101")
    private val cable = line(3, 3, "Cable drop", Tracking.QUANTITY, ArticleUnit.METER, "150")
    private val connectors = line(4, 4, "Conectores", Tracking.QUANTITY, ArticleUnit.UNIT, "4")

    private fun issue(status: IssueStatus = IssueStatus.DELIVERED, ticket: Int? = null, lines: List<IssueLine> = listOf(onu, router, cable, connectors)) = Issue(
        id = 9, code = "S-0009", status = status, origin = "Instalación", installationOrderId = if (ticket == null) 1209 else null, assistanceTicketId = ticket,
        customerName = "LUCIA TORRES", placeName = null, technicianUserId = 7, technicianName = null, requestedByName = null, requestedAt = null, deliveredByName = null,
        deliveredAt = null, rejectReason = null, lines = lines, reportedAt = null, settledByName = null, settledAt = null, retired = emptyList(),
        reportedRetiredNoneNote = null, retiredNoneNote = null,
    )

    private fun TestScope.loaded(issue: Issue = issue()): IssueReportViewModel {
        coEvery { inventory.getIssue(9) } returns InventoryResult.Success(issue)
        val viewModel = IssueReportViewModel(9, inventory, dispatcher)
        viewModel.load()
        advanceUntilIdle()
        return viewModel
    }

    private fun stubReport(captured: io.mockk.CapturingSlot<IssueReport>? = null, result: InventoryResult<Issue> = InventoryResult.Success(issue(IssueStatus.REPORTED))) {
        coEvery { inventory.reportIssue(9, if (captured != null) capture(captured) else any()) } returns result
    }

    @Test
    fun loadsDeliveredUnitsAndMaterialsWithEverythingInstalledByDefault() = runTest(dispatcher) {
        val viewModel = loaded()
        val state = viewModel.uiState.value
        assertEquals(listOf("HWTC1531C0B6", "2231475001101"), state.units.map { it.identifier })
        assertTrue(state.units.all { it.installed })
        assertEquals(listOf("150", "4"), state.materials.map { it.installedText })
        assertEquals(0, state.materials[0].returned?.signum())
        assertTrue(state.canSend)
    }

    @Test
    fun anIssueThatWasNotDeliveredCannotBeReported() = runTest(dispatcher) {
        val viewModel = loaded(issue(IssueStatus.REQUESTED))
        assertEquals(REPORT_NOT_DELIVERED, viewModel.uiState.value.loadError)
        assertNull(viewModel.uiState.value.issue)
    }

    @Test
    fun moduleOffAndLoadFailureAreStates() = runTest(dispatcher) {
        coEvery { inventory.getIssue(9) } returns InventoryResult.ModuleOff
        val off = IssueReportViewModel(9, inventory, dispatcher).also { it.load() }
        advanceUntilIdle()
        assertTrue(off.uiState.value.moduleOff)
        coEvery { inventory.getIssue(9) } returns InventoryResult.Failure("sin red")
        val failed = IssueReportViewModel(9, inventory, dispatcher).also { it.load() }
        advanceUntilIdle()
        assertEquals("sin red", failed.uiState.value.loadError)
    }

    @Test
    fun reportListsInstalledAndReturnedUnitsAndMaterials() = runTest(dispatcher) {
        val sent = slot<IssueReport>()
        stubReport(sent)
        val viewModel = loaded()
        viewModel.setUnitInstalled(2, false)
        viewModel.onInstalledChange(3, "118")
        viewModel.step(4, -2)
        viewModel.send()
        advanceUntilIdle()
        val report = sent.captured
        assertEquals(listOf("HWTC1531C0B6"), report.installed.first { it.articleId == 1L }.identifiers)
        assertEquals(listOf("2231475001101"), report.returned.first { it.articleId == 2L }.identifiers)
        assertEquals(BigDecimal("118"), report.installed.first { it.articleId == 3L }.quantity)
        assertEquals(BigDecimal("32"), report.returned.first { it.articleId == 3L }.quantity)
        assertEquals(BigDecimal("2"), report.installed.first { it.articleId == 4L }.quantity)
        assertEquals(BigDecimal("2"), report.returned.first { it.articleId == 4L }.quantity)
        assertFalse(report.retiredNone)
        assertTrue(report.retired.isEmpty())
    }

    @Test
    fun lineMustBalance() = runTest(dispatcher) {
        val sent = slot<IssueReport>()
        stubReport(sent)
        val viewModel = loaded()
        viewModel.onInstalledChange(3, "118,5")
        val material = viewModel.uiState.value.materials[0]
        assertEquals(BigDecimal("118.5"), material.installed)
        assertEquals(BigDecimal("31.5"), material.returned)
        assertEquals(0, material.delivered.compareTo(material.installed!! + material.returned!!))
        // More than was delivered cannot be installed: the line would not balance.
        viewModel.onInstalledChange(3, "151")
        assertEquals(REPORT_OVER_DELIVERED, viewModel.uiState.value.materials[0].error)
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 0) { inventory.reportIssue(any(), any()) }
        // Units are whole numbers; the stepper never leaves 0..delivered.
        viewModel.onInstalledChange(4, "1.5")
        assertNotNull(viewModel.uiState.value.materials[1].error)
        viewModel.onInstalledChange(4, "4")
        viewModel.step(4, +1)
        assertEquals("4", viewModel.uiState.value.materials[1].installedText)
        viewModel.onInstalledChange(3, "118,5")
        viewModel.send()
        advanceUntilIdle()
        val line = sent.captured
        val total = line.installed.first { it.articleId == 3L }.quantity!! + line.returned.first { it.articleId == 3L }.quantity!!
        assertEquals(0, BigDecimal("150").compareTo(total))
    }

    @Test
    fun wrongSerialKeepsOthers() = runTest(dispatcher) {
        val viewModel = loaded()
        viewModel.setUnitInstalled(2, false)
        viewModel.onInstalledChange(3, "118")
        viewModel.openScanner(ScanTarget.UNITS)
        viewModel.onSerial("2231475001101")
        assertTrue(viewModel.uiState.value.units[1].confirmed)
        viewModel.openScanner(ScanTarget.UNITS)
        viewModel.onSerial("hwtc15a2c3f1")
        val state = viewModel.uiState.value
        val wrong = state.wrongSerial
        assertNotNull(wrong)
        assertEquals("HWTC15A2C3F1", wrong?.serial)
        assertTrue(wrong?.message?.contains("S-0009 lleva: HWTC1531C0B6, 2231475001101") == true)
        // Nothing else was lost.
        assertTrue(state.units[1].confirmed)
        assertFalse(state.units[1].installed)
        assertFalse(state.units[0].confirmed)
        assertEquals("118", state.materials[0].installedText)
        // «Escanear de nuevo» reopens the scanner for the same target; «Escribir la serie» opens it on manual entry.
        viewModel.retryScan(manual = true)
        assertEquals(ScannerRequest(ScanTarget.UNITS, manual = true), viewModel.uiState.value.scanner)
        assertNull(viewModel.uiState.value.wrongSerial)
        viewModel.onSerial(" hwtc1531c0b6 ")
        assertTrue(viewModel.uiState.value.units[0].confirmed)
        assertEquals("118", viewModel.uiState.value.materials[0].installedText)
    }

    @Test
    fun changeNeedsRetiredOrExplicitNone() = runTest(dispatcher) {
        val sent = slot<IssueReport>()
        stubReport(sent)
        val viewModel = loaded(issue(ticket = 3440, lines = listOf(onu)))
        assertTrue(viewModel.uiState.value.isChange)
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 0) { inventory.reportIssue(any(), any()) }
        viewModel.openScanner(ScanTarget.RETIRED)
        viewModel.onSerial("VSOL0029E1F0")
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.setRetiredCondition(ItemCondition.GOOD)
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.setRetiredCharger(true)
        assertTrue(viewModel.uiState.value.canSend)
        viewModel.send()
        advanceUntilIdle()
        assertEquals(listOf("VSOL0029E1F0"), sent.captured.retired.map { it.identifier })
        assertEquals(ItemCondition.GOOD, sent.captured.retired[0].condition)
        assertEquals(true, sent.captured.retired[0].withCharger)
        assertFalse(sent.captured.retiredNone)
        assertNull(sent.captured.retiredNote)
    }

    @Test
    fun explicitNoneUnlocksTheSendAndClearsTheRetiredUnit() = runTest(dispatcher) {
        val sent = slot<IssueReport>()
        stubReport(sent)
        val viewModel = loaded(issue(ticket = 3440, lines = listOf(onu)))
        viewModel.openScanner(ScanTarget.RETIRED)
        viewModel.onSerial("VSOL0029E1F0")
        viewModel.setRetiredNone(true)
        assertEquals("", viewModel.uiState.value.retired.identifier)
        // The Core wants a reason of 5 to 500 characters: without it the report cannot go.
        assertFalse(viewModel.uiState.value.canSend)
        assertEquals(RETIRED_NONE_REASON_ERROR, viewModel.uiState.value.noteError)
        viewModel.setRetiredNote("Casa  ")
        assertFalse(viewModel.uiState.value.canSend)
        viewModel.setRetiredNote("a".repeat(600))
        assertEquals(500, viewModel.uiState.value.retiredNote.length)
        viewModel.setRetiredNote("  El cliente ya la había entregado  ")
        assertTrue(viewModel.uiState.value.canSend)
        assertNull(viewModel.uiState.value.noteError)
        viewModel.send()
        advanceUntilIdle()
        assertTrue(sent.captured.retiredNone)
        assertEquals("El cliente ya la había entregado", sent.captured.retiredNote)
        assertTrue(sent.captured.retired.isEmpty())
    }

    @Test
    fun retiredSerialEqualToWhatWasInstalledIsRejected() = runTest(dispatcher) {
        val viewModel = loaded(issue(ticket = 3440, lines = listOf(onu)))
        viewModel.openScanner(ScanTarget.RETIRED)
        viewModel.onSerial("HWTC1531C0B6")
        assertNotNull(viewModel.uiState.value.wrongSerial)
        assertEquals("", viewModel.uiState.value.retired.identifier)
    }

    @Test
    fun sendsReportOnce() = runTest(dispatcher) {
        val gate = CompletableDeferred<InventoryResult<Issue>>()
        coEvery { inventory.reportIssue(9, any()) } coAnswers { gate.await() }
        val viewModel = loaded()
        viewModel.send()
        viewModel.send()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.sending)
        gate.complete(InventoryResult.Success(issue(IssueStatus.REPORTED)))
        advanceUntilIdle()
        assertEquals(IssueReportNavigation.Sent, viewModel.uiState.value.navigation)
        // After success the answers are locked and sending again does nothing.
        viewModel.setUnitInstalled(1, false)
        viewModel.send()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.units[0].installed)
        coVerify(exactly = 1) { inventory.reportIssue(any(), any()) }
    }

    @Test
    fun retryAfterNetworkErrorSendsOnce() = runTest(dispatcher) {
        coEvery { inventory.reportIssue(9, any()) } returns InventoryResult.Failure(INVENTORY_NO_CONNECTION_MESSAGE)
        val viewModel = loaded()
        viewModel.setUnitInstalled(2, false)
        viewModel.onInstalledChange(3, "118")
        viewModel.send()
        advanceUntilIdle()
        val failed = viewModel.uiState.value
        assertEquals(INVENTORY_NO_CONNECTION_MESSAGE, failed.sendError)
        assertFalse(failed.sending)
        assertFalse(failed.sent)
        assertFalse(failed.units[1].installed)
        assertEquals("118", failed.materials[0].installedText)
        coEvery { inventory.reportIssue(9, any()) } returns InventoryResult.Success(issue(IssueStatus.REPORTED))
        viewModel.send()
        viewModel.send()
        advanceUntilIdle()
        assertEquals(IssueReportNavigation.Sent, viewModel.uiState.value.navigation)
        coVerify(exactly = 2) { inventory.reportIssue(any(), any()) }
    }

    @Test
    fun coreRuleErrorIsShownVerbatim() = runTest(dispatcher) {
        coEvery { inventory.reportIssue(9, any()) } returns InventoryResult.Failure("La serie HWTC1 no se entregó en esta salida.", 400)
        val viewModel = loaded()
        viewModel.send()
        advanceUntilIdle()
        assertEquals("La serie HWTC1 no se entregó en esta salida.", viewModel.uiState.value.sendError)
        assertTrue(viewModel.uiState.value.canSend)
    }

    @Test
    fun moduleOffWhileSendingShowsTheNoticeAndKeepsAnswers() = runTest(dispatcher) {
        coEvery { inventory.reportIssue(9, any()) } returns InventoryResult.ModuleOff
        val viewModel = loaded()
        viewModel.onInstalledChange(3, "100")
        viewModel.send()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.moduleOff)
        assertEquals("100", viewModel.uiState.value.materials[0].installedText)
    }
}
