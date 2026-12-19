package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import com.dscorp.ispadmin.data.model.UserDto
import com.dscorp.ispadmin.data.repository.INVENTORY_NO_CONNECTION_MESSAGE
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.model.inventory.Article
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.domain.model.inventory.NewIssue
import com.dscorp.ispadmin.domain.model.inventory.SuggestedLine
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import com.dscorp.ispadmin.presentation.ui.features.home.FieldGateway
import com.dscorp.ispadmin.presentation.ui.features.home.NOW
import com.dscorp.ispadmin.presentation.ui.features.home.order
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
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
class NewIssueViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val inventory = mockk<InventoryRepository>()
    private val field = mockk<FieldGateway>()
    private val tech = User(id = 7, name = "Marco", lastName = "Salinas", type = User.UserType.TECHNICIAN)

    private val onu = article(1, "ONU", "ONU", Tracking.SERIAL, ArticleUnit.UNIT)
    private val router = article(2, "Router", "ROUTER", Tracking.SERIAL, ArticleUnit.UNIT)
    private val cable = article(3, "Cable drop", "DROP_CABLE", Tracking.QUANTITY, ArticleUnit.METER)
    private val connectors = article(4, "Conectores SC/APC", "CONNECTOR", Tracking.QUANTITY, ArticleUnit.UNIT)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { field.currentUser() } returns tech
        coEvery { field.technicianOrders(7) } returns listOf(
            order(1216, technician = UserDto(id = 7), scheduled = NOW, first = "MARTA", last = "LOZANO RUIZ", address = "Jr. Ayacucho 9, Centro"),
        )
        coEvery { inventory.getArticles() } returns InventoryResult.Success(listOf(onu, router, cable, connectors))
        coEvery { inventory.getSuggestion(1216) } returns InventoryResult.Success(
            listOf(SuggestedLine(1, BigDecimal("1")), SuggestedLine(2, BigDecimal("0")), SuggestedLine(3, BigDecimal("120")), SuggestedLine(4, BigDecimal("4"))),
        )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun article(id: Long, name: String, category: String, tracking: Tracking, unit: ArticleUnit, active: Boolean = true) = Article(
        id = id, name = name, category = category, tracking = tracking, unit = unit, brand = null, model = null, suggestedPerInstall = null, active = active,
    )

    private fun viewModel() = NewIssueViewModel(1216, inventory, field, dispatcher)

    private fun kotlinx.coroutines.test.TestScope.loaded(): NewIssueViewModel {
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()
        return viewModel
    }

    private fun issueDetail(id: Long, status: IssueStatus) = Issue(
        id = id, code = "S-%04d".format(id), status = status, origin = "Instalación", installationOrderId = 1216, assistanceTicketId = null,
        customerName = "MARTA LOZANO", placeName = null, technicianUserId = 7, technicianName = null, requestedByName = null, requestedAt = null,
        deliveredByName = null, deliveredAt = null, rejectReason = null, lines = emptyList(), reportedAt = null, settledByName = null, settledAt = null,
        retired = emptyList(), reportedRetiredNoneNote = null, retiredNoneNote = null,
    )

    private fun summary(id: Long, status: IssueStatus) = IssueSummary(
        id = id, code = "S-%04d".format(id), status = status, origin = "Instalación", customerName = null, placeName = null,
        technicianName = null, requestedAt = null, deliveredAt = null, lineCount = 1, overdueDays = null,
    )

    @Test
    fun prefillsSuggestion() = runTest(dispatcher) {
        val viewModel = loaded()

        val state = viewModel.uiState.value
        assertTrue(state.loaded)
        assertEquals("OI-1216", state.header?.code)
        assertEquals("Marta Lozano Ruiz", state.header?.customer)
        assertEquals("Jr. Ayacucho 9, Centro", state.header?.detail)
        assertEquals(listOf("ONU", "Router"), state.equipment.map { it.name })
        assertEquals(listOf("Cable drop", "Conectores SC/APC"), state.materials.map { it.name })
        assertEquals(listOf("1", "0", "120", "4"), state.lines.map { it.text })
        assertEquals("Sugerida por el plan", state.lines.first().hint)
        assertEquals("Opcional", state.lines[1].hint)
        assertTrue(state.canSend)
    }

    @Test
    fun metersAcceptDecimals() = runTest(dispatcher) {
        val viewModel = loaded()
        val sent = slot<NewIssue>()
        coEvery { inventory.requestIssue(capture(sent)) } returns InventoryResult.Success(issueDetail(9, IssueStatus.REQUESTED))

        viewModel.onQuantityChange(3, "12,5")
        assertNull(viewModel.uiState.value.lines.first { it.articleId == 3L }.error)
        viewModel.send()
        advanceUntilIdle()

        val cableLine = sent.captured.lines.first { it.articleId == 3L }
        assertEquals(0, BigDecimal("12.5").compareTo(cableLine.quantity))
        assertEquals(1216, sent.captured.installationOrderId)
        assertNull(sent.captured.assistanceTicketId)
        // Value 0 (the optional router) is not sent.
        assertFalse(sent.captured.lines.any { it.articleId == 2L })
        assertEquals(NewIssueNavigation.Sent, viewModel.uiState.value.navigation)
    }

    @Test
    fun unitsRequireWholeNumbers() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.onQuantityChange(4, "2.5")
        viewModel.onQuantityChange(1, "1,5")

        val state = viewModel.uiState.value
        assertNotNull(state.lines.first { it.articleId == 4L }.error)
        assertNotNull(state.lines.first { it.articleId == 1L }.error)
        assertFalse(state.canSend)
        viewModel.send()
        advanceUntilIdle()
        coVerify(exactly = 0) { inventory.requestIssue(any()) }

        viewModel.onQuantityChange(4, "3")
        viewModel.onQuantityChange(1, "1")
        assertTrue(viewModel.uiState.value.canSend)
    }

    @Test
    fun existingOpenIssueOpensIt() = runTest(dispatcher) {
        val viewModel = loaded()
        val coreMessage = "La orden 1216 ya tiene abierta la salida S-0007."
        coEvery { inventory.requestIssue(any()) } returns InventoryResult.Failure(coreMessage, 409)
        coEvery { inventory.getIssues(installationOrderId = 1216) } returns InventoryResult.Success(
            listOf(summary(5, IssueStatus.CANCELLED), summary(7, IssueStatus.REQUESTED)),
        )

        viewModel.send()
        advanceUntilIdle()

        val existing = viewModel.uiState.value.existing
        assertEquals(7L, existing?.issueId)
        assertEquals(coreMessage, existing?.message)
        assertFalse(viewModel.uiState.value.sending)

        viewModel.openExisting()
        assertEquals(NewIssueNavigation.OpenIssue(7), viewModel.uiState.value.navigation)
    }

    @Test
    fun retryAfterNetworkErrorSendsOnce() = runTest(dispatcher) {
        val viewModel = loaded()
        val bodies = mutableListOf<NewIssue>()
        var calls = 0
        coEvery { inventory.requestIssue(capture(bodies)) } answers {
            calls++
            if (calls == 1) InventoryResult.Failure(INVENTORY_NO_CONNECTION_MESSAGE) else InventoryResult.Success(issueDetail(9, IssueStatus.REQUESTED))
        }
        viewModel.onQuantityChange(3, "130")

        viewModel.send()
        advanceUntilIdle()

        assertEquals(INVENTORY_NO_CONNECTION_MESSAGE, viewModel.uiState.value.sendError)
        assertEquals(listOf("1", "0", "130", "4"), viewModel.uiState.value.lines.map { it.text })
        assertFalse(viewModel.uiState.value.sending)

        // A double tap on «Reintentar» resends exactly once.
        viewModel.send()
        viewModel.send()
        advanceUntilIdle()

        coVerify(exactly = 2) { inventory.requestIssue(any()) }
        assertEquals(bodies[0], bodies[1])
        assertNull(viewModel.uiState.value.sendError)
        assertEquals(NewIssueNavigation.Sent, viewModel.uiState.value.navigation)
    }

    @Test
    fun addedArticleIsSentAndModuleOffShowsNotice() = runTest(dispatcher) {
        coEvery { inventory.getArticles() } returns InventoryResult.Success(listOf(onu, router, cable, connectors, article(5, "Roseta óptica", "OTHER_MATERIAL", Tracking.QUANTITY, ArticleUnit.UNIT)))
        val viewModel = loaded()
        val reloaded = viewModel
        assertEquals(listOf(5L), viewModel.uiState.value.pickable.map { it.id })

        reloaded.addArticle(5)
        assertEquals("1", reloaded.uiState.value.lines.last().text)
        assertEquals("Agregado por ti", reloaded.uiState.value.lines.last().hint)
        assertTrue(reloaded.uiState.value.pickable.isEmpty())

        coEvery { inventory.requestIssue(any()) } returns InventoryResult.ModuleOff
        viewModel.send()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.moduleOff)
    }

    @Test
    fun stepButtonsNeverGoBelowZero() = runTest(dispatcher) {
        val viewModel = loaded()

        viewModel.step(2, -1)
        assertEquals("0", viewModel.uiState.value.lines.first { it.articleId == 2L }.text)
        viewModel.step(2, +1)
        assertEquals("1", viewModel.uiState.value.lines.first { it.articleId == 2L }.text)
    }

    @Test
    fun loadFailureKeepsRetry() = runTest(dispatcher) {
        coEvery { inventory.getSuggestion(1216) } returns InventoryResult.Failure("La orden 1216 no existe.")
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()
        assertEquals("La orden 1216 no existe.", viewModel.uiState.value.loadError)
        assertFalse(viewModel.uiState.value.loaded)

        coEvery { inventory.getSuggestion(1216) } returns InventoryResult.Success(emptyList())
        viewModel.reload()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loaded)
        assertTrue(viewModel.uiState.value.lines.isEmpty())
        assertFalse(viewModel.uiState.value.canSend)
    }

    @Test
    fun badRequestMentioningOpenIsNotAConflict() = runTest(dispatcher) {
        val viewModel = loaded()
        coEvery { inventory.requestIssue(any()) } returns InventoryResult.Failure("La cantidad abierta no es válida.", 400)

        viewModel.send()
        advanceUntilIdle()

        coVerify(exactly = 0) { inventory.getIssues(installationOrderId = any()) }
        assertEquals("La cantidad abierta no es válida.", viewModel.uiState.value.sendError)
        assertFalse(viewModel.uiState.value.sendBlocked)
    }

    @Test
    fun conflictWithNoOpenIssueHidesRetry() = runTest(dispatcher) {
        val viewModel = loaded()
        coEvery { inventory.requestIssue(any()) } returns InventoryResult.Failure("La orden 1216 ya está cerrada.", 409)
        coEvery { inventory.getIssues(installationOrderId = 1216) } returns InventoryResult.Success(listOf(summary(5, IssueStatus.CANCELLED)))

        viewModel.send()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.existing)
        assertTrue(viewModel.uiState.value.sendBlocked)
        assertEquals("La orden 1216 ya está cerrada.", viewModel.uiState.value.sendError)
    }

    @Test
    fun sendingStaysLockedAfterSuccess() = runTest(dispatcher) {
        val viewModel = loaded()
        coEvery { inventory.requestIssue(any()) } returns InventoryResult.Success(issueDetail(9, IssueStatus.REQUESTED))

        viewModel.send()
        advanceUntilIdle()
        viewModel.send()
        advanceUntilIdle()

        coVerify(exactly = 1) { inventory.requestIssue(any()) }
        assertTrue(viewModel.uiState.value.sending)
    }
}
