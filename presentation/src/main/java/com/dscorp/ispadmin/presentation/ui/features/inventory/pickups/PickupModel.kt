package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.domain.model.inventory.PickupRow
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.PickupUnit
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import com.dscorp.ispadmin.presentation.util.clock12
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime

const val PICKUP_ORIGIN = "INVENTORY"
private const val PICKUP_CATEGORY = "recojo de equipo"

private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "set", "oct", "nov", "dic")

private fun normalizeCategory(raw: String): String =
    Normalizer.normalize(raw, Normalizer.Form.NFD).filter { it.category != CharCategory.NON_SPACING_MARK }
        .lowercase().trim().replace(Regex("\\s+"), " ")

/** Ruling A7: a pickup ticket is made by the warehouse (origin INVENTORY) and carries the category «Recojo de equipo». */
fun isPickupTicket(origin: String?, category: String): Boolean =
    origin?.trim().equals(PICKUP_ORIGIN, ignoreCase = true) && normalizeCategory(category) == PICKUP_CATEGORY

/** «31 días» / «1 día» / «hoy»; null when the date is unknown. Never negative. */
fun daysSince(from: LocalDate?, today: LocalDate): Int? = from?.let { java.time.temporal.ChronoUnit.DAYS.between(it, today).toInt().coerceAtLeast(0) }

fun daysLabel(days: Int): String = if (days == 1) "1 día" else "$days días"

fun sinceBajaLabel(days: Int): String = when (days) {
    0 -> "dada de baja hoy"
    1 -> "dada de baja hace 1 día"
    else -> "dada de baja hace $days días"
}

/** The day the service was cancelled; the ticket's creation when the Core has no cancellation date (or predates the field). */
fun bajaDate(ticket: PickupTicket): LocalDate? = (ticket.cancelledAt ?: ticket.createdAt)?.toLocalDate()

/** «#1544 · dada de baja hace 10 días»; null with neither. */
fun pickupSubtitle(ticket: PickupTicket, today: LocalDate): String? =
    listOfNotNull(ticket.subscriptionId?.let { "#$it" }, daysSince(bajaDate(ticket), today)?.let(::sinceBajaLabel))
        .joinToString(" · ").ifEmpty { null }

/** «Ticket T-3415 · creado automáticamente tras la baja del 11 dic 2026. Este ticket no envía encuesta…» */
fun pickupFooter(ticket: PickupTicket): String =
    listOfNotNull("Ticket T-${ticket.ticketId}", bajaDate(ticket)?.let { "creado automáticamente tras la baja del ${fullDate(it)}" })
        .joinToString(" · ") + ". $PICKUP_TICKET_FOOTER"

/** «17 nov 2026» */
fun fullDate(date: LocalDate): String = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]} ${date.year}"

fun dayLabel(at: LocalDateTime, today: LocalDate): String =
    if (at.toLocalDate() == today) "Hoy" else "${at.dayOfMonth} ${MONTHS[at.monthValue - 1]}"

/** «ONU VSOL V2804», «Antena LiteBeam M5»: the type word plus brand and model when the Core has them. */
fun unitTitle(unit: PickupUnit): String {
    val type = when (unit.type?.uppercase()) {
        "ONU" -> "ONU"
        "ROUTER" -> "Router"
        "ANTENNA" -> "Antena"
        "REPEATER" -> "Repetidor"
        "TV_DECODER" -> "Decodificador"
        else -> "Equipo"
    }
    return listOfNotNull(type, unit.brand?.takeIf { it.isNotBlank() }, unit.model?.takeIf { it.isNotBlank() }).joinToString(" ")
}

enum class PickupListMode(val title: String, val emptyTitle: String, val emptyMessage: String) {
    MINE("Mis recojos", "No tienes recojos asignados", "Cuando te asignen un recojo de equipo, aparecerá aquí."),
    UNASSIGNED("Sin asignar", "No hay recojos sin asignar", "Todos los recojos de equipo ya tienen técnico."),
}

/** Ruling A5: «Sin asignar» only for an «all» notice received by ADMIN or SECRETARY; technicians always see their own. */
fun pickupListMode(scope: ReminderScope?, role: UserType?): PickupListMode = when (role) {
    UserType.TECHNICIAN, null -> PickupListMode.MINE
    else -> if (scope == ReminderScope.OWN) PickupListMode.MINE else PickupListMode.UNASSIGNED
}

/** One ticket of the list: the Core sends one row per unit, the screen shows one card per ticket. */
data class PickupGroup(
    val key: String,
    val ticketId: Int?,
    val customer: String?,
    val subscriptionId: Int?,
    val place: String?,
    val articles: List<String>,
    val days: Int?,
    val overdue: Boolean,
    val reported: Boolean,
)

/** Rows grouped per ticket, the oldest baja first (most days on top, unknown days last). */
fun groupPickups(rows: List<PickupRow>): List<PickupGroup> =
    rows.groupBy { it.ticketId?.let { id -> "t$id" } ?: "i${it.itemId}" }.map { (key, group) ->
        val first = group.first()
        PickupGroup(
            key = key,
            ticketId = first.ticketId,
            customer = group.firstNotNullOfOrNull { it.customer },
            subscriptionId = first.subscriptionId,
            place = group.firstNotNullOfOrNull { it.place },
            articles = group.mapNotNull { it.article?.takeIf { name -> name.isNotBlank() } },
            days = group.mapNotNull { it.days }.maxOrNull(),
            overdue = group.any { it.overdue },
            reported = group.all { it.fieldReportHasUnits },
        )
    }.sortedWith(compareByDescending<PickupGroup> { it.days ?: -1 }.thenBy { it.customer.orEmpty() })

/** Rows of the chosen list: the technician's own come already scoped by the Core; others are filtered here. */
fun pickupRowsFor(mode: PickupListMode, role: UserType?, userId: Int?, rows: List<PickupRow>): List<PickupRow> = when (mode) {
    PickupListMode.UNASSIGNED -> rows.filter { it.technicianId == null }
    PickupListMode.MINE -> if (role == UserType.TECHNICIAN) rows else rows.filter { it.technicianId != null && it.technicianId == userId }
}

const val PICKUP_REGISTER_AGAIN = "Registrar de nuevo"
const val FIELD_NOTE_TITLE = "Nota del técnico"

/** A pickup counts as registered only when the technician reported at least one unit; a note alone («No se pudo recoger») does not. */
fun PickupTicket.hasCollectedUnits(): Boolean = fieldReport?.items?.isNotEmpty() == true

fun registerLabel(ticket: PickupTicket): String = if (ticket.hasCollectedUnits()) PICKUP_REGISTER_AGAIN else PICKUP_REGISTER

/** The technician's saved note, as the ticket block shows it. */
data class FieldNote(val title: String, val whenText: String?, val text: String)

/** «No se pudo recoger · Hoy 1:30 a. m. · Luis» plus the note; «Nota del técnico» when units were also collected; null without a note. */
fun fieldNote(ticket: PickupTicket, today: LocalDate): FieldNote? {
    val report = ticket.fieldReport ?: return null
    val text = report.note?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val whenText = listOfNotNull(
        report.reportedAt?.let { "${dayLabel(it, today)} ${clock12(it.hour, it.minute)}" },
        report.reportedByName?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifEmpty { null }
    return FieldNote(if (report.items.isEmpty()) PICKUP_NOT_COLLECTED else FIELD_NOTE_TITLE, whenText, text)
}
