package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.presentation.ui.features.inventory.common.SerialDetector
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import com.dscorp.ispadmin.presentation.ui.features.inventory.MODULE_OFF_TITLE
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1600dp")
class IssueReportScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val onu = IssueLine(1, 1, "ONU", Tracking.SERIAL, ArticleUnit.UNIT, BigDecimal.ONE, BigDecimal.ONE, 10, "HWTC1531C0B6", null, null, null, null)
    private val router = IssueLine(2, 2, "Router", Tracking.SERIAL, ArticleUnit.UNIT, BigDecimal.ONE, BigDecimal.ONE, 20, "2231475001101", null, null, null, null)
    private val cable = IssueLine(3, 3, "Cable drop", Tracking.QUANTITY, ArticleUnit.METER, BigDecimal("150"), BigDecimal("150"), null, null, null, null, null, null)

    private fun issue(ticket: Int? = null, lines: List<IssueLine> = listOf(onu, router, cable)) = Issue(
        id = 5, code = "S-0005", status = IssueStatus.DELIVERED, origin = "Instalación", installationOrderId = if (ticket == null) 1209 else null, assistanceTicketId = ticket,
        customerName = "LUCIA TORRES", placeName = null, technicianUserId = 7, technicianName = null, requestedByName = null, requestedAt = null, deliveredByName = null,
        deliveredAt = null, rejectReason = null, lines = lines, reportedAt = null, settledByName = null, settledAt = null, retired = emptyList(),
        reportedRetiredNoneNote = null, retiredNoneNote = null,
    )

    private fun state(issue: Issue = issue(), build: IssueReportUiState.() -> IssueReportUiState = { this }): IssueReportUiState {
        val units = issue.lines.filter { it.tracking == Tracking.SERIAL }.map { UnitAnswer(it) }
        val materials = issue.lines.filter { it.tracking != Tracking.SERIAL }.map { MaterialAnswer(it, it.deliveredQty.toString()) }
        return IssueReportUiState(issue = issue, units = units, materials = materials).build()
    }

    @Test
    fun entregaShowsUnitsMaterialsAndTheFixedFooter() {
        var sends = 0
        compose.setContent { MaterialTheme { IssueReportContent(state(), IssueReportActions(onSend = { sends++ })) } }

        compose.onNodeWithText("OI-1209 · lo instalado y lo que vuelve").assertIsDisplayed()
        compose.onNodeWithText("ONU · HWTC1531C0B6").assertIsDisplayed()
        compose.onNodeWithText("Instalada").assertIsDisplayed()
        compose.onNodeWithText("La devuelvo").assertIsDisplayed()
        compose.onNodeWithText("Instalado").assertIsDisplayed()
        compose.onNodeWithText("Lo devuelvo").assertIsDisplayed()
        compose.onNodeWithText("Llevaste 150 m · devuelves 0 m").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(REPORT_FOOTER).assertIsDisplayed()
        compose.onNodeWithTag(IssueReportTestTags.SEND).assertIsEnabled().performClick()
        assertEquals(1, sends)
    }

    @Test
    fun changeShowsRetiredBlockAndBlocksSendUntilAnswered() {
        compose.setContent { MaterialTheme { IssueReportContent(state(issue(ticket = 3440, lines = listOf(onu))), IssueReportActions()) } }

        compose.onNodeWithText("T-3440 · cambio de ONU").assertIsDisplayed()
        compose.onNodeWithText("Retiraste al cliente").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(CHANGE_RETIRED_HINT).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(IssueReportTestTags.SEND).assertIsNotEnabled()
    }

    @Test
    fun noneAsksForAReasonWithInlineError() {
        var typed = ""
        compose.setContent {
            MaterialTheme { IssueReportContent(state(issue(ticket = 3440, lines = listOf(onu))) { copy(retiredNone = true) }, IssueReportActions(onRetiredNote = { typed = it })) }
        }

        compose.onNodeWithText(RETIRED_NONE_REASON_LABEL).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(RETIRED_NONE_REASON_ERROR).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(IssueReportTestTags.SEND).assertIsNotEnabled()
        compose.onNodeWithTag(IssueReportTestTags.RETIRED_NOTE).performTextInput("Ya no estaba")
        assertEquals("Ya no estaba", typed)
    }

    @Test
    fun noneWithReasonEnablesSend() {
        compose.setContent {
            MaterialTheme { IssueReportContent(state(issue(ticket = 3440, lines = listOf(onu))) { copy(retiredNone = true, retiredNote = "Ya no estaba") }, IssueReportActions()) }
        }
        compose.onNodeWithTag(IssueReportTestTags.SEND).assertIsEnabled()
    }

    @Test
    fun backFromWrongSerialReturnsToTheReport() {
        var dismissed = 0
        val wrong = WrongSerial("X1", "Esta serie no corresponde", "No es.", ScanTarget.UNITS)
        compose.setContent { MaterialTheme { IssueReportContent(state { copy(wrongSerial = wrong) }, IssueReportActions(onDismissWrongSerial = { dismissed++ })) } }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun backFromTheScannerClosesIt() {
        var closed = 0
        compose.setContent { MaterialTheme { IssueReportContent(state { copy(scanner = ScannerRequest(ScanTarget.UNITS, manual = true)) }, IssueReportActions(onCloseScanner = { closed++ }), detector = object : SerialDetector { override fun detect(image: androidx.camera.core.ImageProxy, onText: (String) -> Unit) = image.close() }) } }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test
    fun wrongSerialScreenOffersScanAgainAndTyping() {
        val again = mutableListOf<Boolean>()
        val wrong = WrongSerial("HWTC15A2C3F1", "Esta serie no corresponde", "La serie HWTC15A2C3F1 no es de esta salida.", ScanTarget.UNITS)
        compose.setContent { MaterialTheme { IssueReportContent(state { copy(wrongSerial = wrong) }, IssueReportActions(onRetryScan = { again += it })) } }

        compose.onNodeWithText("HWTC15A2C3F1").assertIsDisplayed()
        compose.onNodeWithText("La serie HWTC15A2C3F1 no es de esta salida.").assertIsDisplayed()
        compose.onNodeWithText("Escanear de nuevo").performClick()
        compose.onNodeWithText("Escribir la serie").performClick()
        assertEquals(listOf(false, true), again)
    }

    @Test
    fun sendErrorShowsRetry() {
        var retries = 0
        compose.setContent { MaterialTheme { IssueReportContent(state { copy(sendError = "Sin conexión.") }, IssueReportActions(onSend = { retries++ })) } }
        compose.onNodeWithText("Sin conexión.").assertIsDisplayed()
        compose.onNodeWithTag(IssueReportTestTags.RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun moduleOffShowsNotice() {
        compose.setContent { MaterialTheme { IssueReportContent(IssueReportUiState(moduleOff = true), IssueReportActions()) } }
        compose.onNodeWithText(MODULE_OFF_TITLE).assertIsDisplayed()
    }

    @Test
    fun loadErrorOffersRetry() {
        var reloads = 0
        compose.setContent { MaterialTheme { IssueReportContent(IssueReportUiState(loadError = "Sin conexión."), IssueReportActions(onReload = { reloads++ })) } }
        compose.onNodeWithText("Reintentar").performClick()
        assertEquals(1, reloads)
    }

    @Test
    fun emptyIssueShowsEmptyState() {
        compose.setContent { MaterialTheme { IssueReportContent(state(issue(lines = emptyList())), IssueReportActions()) } }
        compose.onNodeWithText("Sin equipos ni materiales").assertIsDisplayed()
    }

    @Test
    fun deliveredIssueDetailOffersRendir() {
        var reported = 0L
        val detail = IssueDetailUiState(issue = issue())
        compose.setContent { MaterialTheme { IssueDetailContent(detail, {}, {}, onReport = { reported = it }) } }
        compose.onNodeWithTag(ISSUE_REPORT_BUTTON).performScrollTo().performClick()
        assertEquals(5L, reported)
    }
}
