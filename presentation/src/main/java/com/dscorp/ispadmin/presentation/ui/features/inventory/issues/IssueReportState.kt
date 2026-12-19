package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import com.dscorp.ispadmin.domain.model.inventory.ArticleUnit
import com.dscorp.ispadmin.domain.model.inventory.Issue
import com.dscorp.ispadmin.domain.model.inventory.IssueLine
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import java.math.BigDecimal

const val REPORT_LOAD_ERROR = "No se pudo cargar la salida. Revisa tu conexión y vuelve a intentar."
const val REPORT_NOT_DELIVERED = "Esta salida todavía no se puede rendir: secretaría debe entregarla primero."
const val REPORT_FOOTER = "Es solo un informe: el stock se mueve cuando secretaría confirma."
const val REPORT_SEND = "Enviar rendición"
const val RETIRED_NONE_REASON_LABEL = "Por qué no la retiraste"
const val RETIRED_NONE_REASON_ERROR = "Cuéntalo en al menos 5 letras."
const val RETIRED_NOTE_MIN = 5
const val RETIRED_NOTE_MAX = 500
const val REPORT_OVER_DELIVERED = "No puede pasar de lo que llevaste."

/** What the technician is scanning: one of the delivered units, or the unit taken back from the customer. */
enum class ScanTarget { UNITS, RETIRED }

/** The scanner sheet is open for [target]; [manual] starts it on «Escribir la serie». */
data class ScannerRequest(val target: ScanTarget, val manual: Boolean = false)

/** A scanned or typed serial that does not belong. The report answers stay as they were. */
data class WrongSerial(val serial: String, val title: String, val message: String, val target: ScanTarget)

/** One delivered unit (a SERIAL line) and what the technician says about it. */
data class UnitAnswer(val line: IssueLine, val installed: Boolean = true, val confirmed: Boolean = false) {
    val identifier: String get() = line.identifier.orEmpty()
}

/** One delivered material (a QUANTITY line): how much went in; the rest comes back. */
data class MaterialAnswer(val line: IssueLine, val installedText: String) {
    val delivered: BigDecimal get() = line.deliveredQty ?: line.requestedQty
    private val parsed: Parsed get() = parseQuantity(installedText, line.unit)
    val installed: BigDecimal? get() = (parsed as? Parsed.Valid)?.value?.takeIf { it <= delivered }
    val returned: BigDecimal? get() = installed?.let { delivered - it }
    val error: String?
        get() = when (val value = parsed) {
            is Parsed.Invalid -> value.message
            is Parsed.Valid -> if (value.value > delivered) REPORT_OVER_DELIVERED else null
        }
    val unit: ArticleUnit get() = line.unit
}

/** The unit taken back in a change ticket: serial, how it is and whether the charger came with it. */
data class RetiredAnswer(val identifier: String = "", val condition: ItemCondition? = null, val withCharger: Boolean? = null) {
    val complete: Boolean get() = identifier.isNotBlank() && condition != null && withCharger != null
}

data class IssueReportUiState(
    val loading: Boolean = false,
    val loadError: String? = null,
    val moduleOff: Boolean = false,
    val issue: Issue? = null,
    val units: List<UnitAnswer> = emptyList(),
    val materials: List<MaterialAnswer> = emptyList(),
    val retired: RetiredAnswer = RetiredAnswer(),
    val retiredNone: Boolean = false,
    /** Why nothing was taken back; the Core requires 5 to 500 characters when [retiredNone] is set. */
    val retiredNote: String = "",
    val scanner: ScannerRequest? = null,
    val wrongSerial: WrongSerial? = null,
    val sending: Boolean = false,
    val sendError: String? = null,
    /** The report went through: the answers are locked and the screen is about to leave. */
    val sent: Boolean = false,
    val navigation: IssueReportNavigation? = null,
) {
    /** A ticket issue is a ONU change: the unit taken back from the customer is part of the report. */
    val isChange: Boolean get() = issue?.assistanceTicketId != null
    val isEmpty: Boolean get() = issue != null && units.isEmpty() && materials.isEmpty()
    val noteValid: Boolean get() = retiredNote.trim().length in RETIRED_NOTE_MIN..RETIRED_NOTE_MAX
    /** The note is only asked for, and only checked, once «No la retiré» is chosen. */
    val noteError: String? get() = if (retiredNone && !noteValid) RETIRED_NONE_REASON_ERROR else null
    val changeAnswered: Boolean get() = !isChange || (retiredNone && noteValid) || (!retiredNone && retired.complete)
    val canSend: Boolean
        get() = issue != null && !sending && !sent && !isEmpty && materials.none { it.error != null } && changeAnswered
}

sealed interface IssueReportNavigation {
    data object Sent : IssueReportNavigation
}
