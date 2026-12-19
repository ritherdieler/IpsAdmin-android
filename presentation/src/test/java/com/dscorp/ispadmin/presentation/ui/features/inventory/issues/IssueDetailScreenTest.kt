package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import com.dscorp.ispadmin.presentation.ui.features.inventory.MODULE_OFF_TITLE
import io.mockk.coEvery
import io.mockk.mockk
import java.math.BigDecimal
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1600dp")
class IssueDetailScreenTest {
    @get:Rule val compose = createComposeRule()
    private val dispatcher = StandardTestDispatcher()

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val delivered = Issue(
        id = 5, code = "S-0005", status = IssueStatus.DELIVERED, origin = "Instalación", installationOrderId = 1209, assistanceTicketId = null,
        customerName = "LUCIA TORRES", placeName = "Casa Blanca", technicianUserId = 7, technicianName = null, requestedByName = null,
        requestedAt = LocalDateTime.of(2026, 12, 18, 9, 30), deliveredByName = null, deliveredAt = LocalDateTime.of(2026, 12, 18, 14, 5),
        rejectReason = null,
        lines = listOf(
            IssueLine(1, 1, "ONU", Tracking.SERIAL, ArticleUnit.UNIT, BigDecimal.ONE, BigDecimal.ONE, 9, "HWTC15F5E946", null, null, null, null),
            IssueLine(2, 2, "Cable drop", Tracking.QUANTITY, ArticleUnit.METER, BigDecimal("150.00"), BigDecimal("150.00"), null, null, null, null, null, null),
        ),
        reportedAt = null, settledByName = null, settledAt = null, retired = emptyList(), reportedRetiredNoneNote = null, retiredNoneNote = null,
    )

    @Test
    fun showsLinesQuantitiesSerialsAndStatus() {
        compose.setContent { MaterialTheme { IssueDetailContent(IssueDetailUiState(issue = delivered), {}, {}) } }

        compose.onNodeWithText("S-0005").assertIsDisplayed()
        compose.onNodeWithText("Listo para recoger").assertIsDisplayed()
        compose.onNodeWithText("Lucia Torres").assertIsDisplayed()
        compose.onNodeWithText("Pedido: 1 · Entregado: 1").assertIsDisplayed()
        compose.onNodeWithText("Serie HWTC15F5E946").assertIsDisplayed()
        compose.onNodeWithText("Pedido: 150 m · Entregado: 150 m").assertIsDisplayed()
        compose.onNodeWithText("Entregado el 18/12/2026 · 2:05 p. m.").assertIsDisplayed()
    }

    @Test
    fun errorRetryAndBack() {
        var retries = 0
        var backs = 0
        compose.setContent { MaterialTheme { IssueDetailContent(IssueDetailUiState(error = "Sin conexión."), { backs++ }, { retries++ }) } }

        compose.onNodeWithText("Reintentar").performClick()
        compose.onNodeWithContentDescription("Atrás").performClick()

        assertEquals(1, retries)
        assertEquals(1, backs)
    }

    @Test
    fun moduleOffShowsNotice() {
        compose.setContent { MaterialTheme { IssueDetailContent(IssueDetailUiState(moduleOff = true), {}, {}) } }

        compose.onNodeWithText(MODULE_OFF_TITLE).assertIsDisplayed()
    }

    @Test
    fun viewModelLoadsAndRetries() = runTest(dispatcher) {
        Dispatchers.setMain(dispatcher)
        val inventory = mockk<InventoryRepository>()
        coEvery { inventory.getIssue(5) } returns InventoryResult.Failure("Sin conexión.")
        val viewModel = IssueDetailViewModel(5, inventory, dispatcher)

        viewModel.load()
        advanceUntilIdle()
        assertEquals("Sin conexión.", viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.issue)

        coEvery { inventory.getIssue(5) } returns InventoryResult.Success(delivered)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals("S-0005", viewModel.uiState.value.issue?.code)
        assertNull(viewModel.uiState.value.error)

        coEvery { inventory.getIssue(5) } returns InventoryResult.ModuleOff
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.moduleOff)
    }
}
