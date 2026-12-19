package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueReport
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.domain.model.inventory.ReportedLine
import com.dscorp.ispadmin.domain.model.inventory.RetiredReport
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_INPUT_LENGTH = 8

/** Series are compared without spaces and in capitals, as the Core does. */
fun normalizeSerial(raw: String): String = raw.filterNot { it.isWhitespace() }.uppercase()

/** «Rendir salida»: what went in, what comes back and, in a ONU change, the unit taken from the customer. */
class IssueReportViewModel(
    private val issueId: Long,
    private val inventory: InventoryRepository,
    private val mainImmediate: CoroutineDispatcher,
) : ViewModel() {
    private val state = MutableStateFlow(IssueReportUiState())
    val uiState: StateFlow<IssueReportUiState> = state

    fun load() {
        val current = state.value
        if (current.issue == null && !current.loading) reload()
    }

    fun reload() {
        if (state.value.loading) return
        state.update { it.copy(loading = true, loadError = null, moduleOff = false) }
        viewModelScope.launch(mainImmediate) {
            state.value = when (val result = inventory.getIssue(issueId)) {
                is InventoryResult.Success -> prepared(result.data)
                InventoryResult.ModuleOff -> IssueReportUiState(moduleOff = true)
                is InventoryResult.Failure -> IssueReportUiState(loadError = result.message)
            }
        }
    }

    private fun prepared(issue: Issue): IssueReportUiState {
        if (issue.status != IssueStatus.DELIVERED) return IssueReportUiState(loadError = REPORT_NOT_DELIVERED)
        val units = issue.lines.filter { it.tracking == Tracking.SERIAL && it.identifier != null }.map { UnitAnswer(it) }
        val materials = issue.lines.filter { it.tracking != Tracking.SERIAL }.map { MaterialAnswer(it, (it.deliveredQty ?: it.requestedQty).stripTrailingZeros().toPlainString()) }
        return IssueReportUiState(issue = issue, units = units, materials = materials)
    }

    fun setUnitInstalled(lineId: Long, installed: Boolean) = edit {
        it.copy(units = it.units.map { unit -> if (unit.line.id == lineId) unit.copy(installed = installed) else unit })
    }

    fun onInstalledChange(lineId: Long, raw: String) {
        val text = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(MAX_INPUT_LENGTH)
        updateMaterial(lineId) { it.copy(installedText = text) }
    }

    /** The − and + buttons: one unit or one meter at a time, within 0 and what was delivered. */
    fun step(lineId: Long, delta: Int) = updateMaterial(lineId) { material ->
        val current = (parseQuantity(material.installedText, material.unit) as? Parsed.Valid)?.value ?: BigDecimal.ZERO
        val next = (current + BigDecimal(delta)).max(BigDecimal.ZERO).min(material.delivered)
        material.copy(installedText = next.stripTrailingZeros().toPlainString())
    }

    private fun updateMaterial(lineId: Long, change: (MaterialAnswer) -> MaterialAnswer) = edit {
        it.copy(materials = it.materials.map { material -> if (material.line.id == lineId) change(material) else material })
    }

    fun setRetiredCondition(condition: ItemCondition) = edit { it.copy(retired = it.retired.copy(condition = condition), retiredNone = false) }

    fun setRetiredCharger(withCharger: Boolean) = edit { it.copy(retired = it.retired.copy(withCharger = withCharger), retiredNone = false) }

    /** «No la retiré»: the answer is explicit, so a change ticket can be sent without a retired unit. */
    fun setRetiredNone(none: Boolean) = edit { it.copy(retiredNone = none, retired = if (none) RetiredAnswer() else it.retired) }

    fun setRetiredNote(raw: String) = edit { it.copy(retiredNote = raw.take(RETIRED_NOTE_MAX)) }

    fun openScanner(target: ScanTarget, manual: Boolean = false) = edit { it.copy(scanner = ScannerRequest(target, manual), wrongSerial = null) }

    fun closeScanner() = state.update { it.copy(scanner = null) }

    /** A serial came from the camera or from the keyboard; the target is the one the scanner was opened for. */
    fun onSerial(raw: String) {
        val current = state.value
        val target = current.scanner?.target ?: return
        val serial = normalizeSerial(raw)
        if (serial.isEmpty() || current.sent) return
        when (target) {
            ScanTarget.UNITS -> confirmUnit(serial)
            ScanTarget.RETIRED -> setRetired(serial)
        }
    }

    private fun confirmUnit(serial: String) {
        val current = state.value
        val match = current.units.firstOrNull { normalizeSerial(it.identifier) == serial }
        if (match == null) {
            val expected = current.units.joinToString(", ") { it.identifier }
            val code = current.issue?.let { it.code } ?: "esta salida"
            val message = if (expected.isEmpty()) "La serie $serial no es de esta salida." else "La serie $serial no es de esta salida. $code lleva: $expected. Escanea la que te entregaron."
            state.update { it.copy(scanner = null, wrongSerial = WrongSerial(serial, "Esta serie no corresponde", message, ScanTarget.UNITS)) }
            return
        }
        state.update { it.copy(scanner = null, wrongSerial = null, units = it.units.map { unit -> if (unit.line.id == match.line.id) unit.copy(confirmed = true) else unit }) }
    }

    private fun setRetired(serial: String) {
        val current = state.value
        if (current.units.any { it.installed && normalizeSerial(it.identifier) == serial }) {
            val message = "La serie $serial es la que instalaste, no la que retiraste. Escanea la unidad que sacaste de casa del cliente."
            state.update { it.copy(scanner = null, wrongSerial = WrongSerial(serial, "Esta serie no corresponde", message, ScanTarget.RETIRED)) }
            return
        }
        state.update { it.copy(scanner = null, wrongSerial = null, retiredNone = false, retired = it.retired.copy(identifier = serial)) }
    }

    /** «Escanear de nuevo» / «Escribir la serie» on the error screen: back to the scanner, answers untouched. */
    fun retryScan(manual: Boolean) {
        val target = state.value.wrongSerial?.target ?: return
        state.update { it.copy(wrongSerial = null, scanner = ScannerRequest(target, manual)) }
    }

    fun dismissWrongSerial() = state.update { it.copy(wrongSerial = null) }

    /** Sends the report; also the «Reintentar» action. Ignored while one is running or after it went through. */
    fun send() {
        val current = state.value
        val issue = current.issue ?: return
        if (!current.canSend) return
        val report = buildReport(current)
        state.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch(mainImmediate) {
            when (val result = inventory.reportIssue(issue.id, report)) {
                // `sending` stays true on success: the answers are locked and a late tap must not send again.
                is InventoryResult.Success -> state.update { it.copy(sent = true, navigation = IssueReportNavigation.Sent) }
                InventoryResult.ModuleOff -> state.update { it.copy(sending = false, moduleOff = true) }
                is InventoryResult.Failure -> state.update { it.copy(sending = false, sendError = result.message) }
            }
        }
    }

    private fun buildReport(current: IssueReportUiState): IssueReport {
        fun unitsLines(installed: Boolean) = current.units.filter { it.installed == installed }
            .groupBy { it.line.articleId }
            .map { (articleId, group) -> ReportedLine(articleId, identifiers = group.map { it.identifier }) }
        fun materialLines(quantity: (MaterialAnswer) -> BigDecimal?) = current.materials.mapNotNull { material ->
            quantity(material)?.takeIf { it.signum() > 0 }?.let { ReportedLine(material.line.articleId, quantity = it) }
        }
        val retired = current.retired
        val reportsRetired = current.isChange && !current.retiredNone && retired.complete
        return IssueReport(
            installed = unitsLines(true) + materialLines { it.installed },
            returned = unitsLines(false) + materialLines { it.returned },
            retired = if (reportsRetired) listOfNotNull(retired.condition?.let { RetiredReport(retired.identifier, it, retired.withCharger) }) else emptyList(),
            retiredNone = current.isChange && current.retiredNone,
            retiredNote = if (current.isChange && current.retiredNone) current.retiredNote.trim() else null,
        )
    }

    fun navigationHandled() = state.update { it.copy(navigation = null) }

    /** Any change to the answers clears the last send error and is refused while sending and once the report went through. */
    private fun edit(change: (IssueReportUiState) -> IssueReportUiState) = state.update {
        if (it.sent || it.sending) it else change(it).copy(sendError = null)
    }
}
