package com.dscorp.ispadmin.domain.model.inventory

import java.time.LocalDate
import java.time.LocalDateTime

/** One unit to collect; the same ticket can appear in several rows. */
data class PickupRow(
    val itemId: Long,
    val article: String?,
    val identifier: String?,
    val subscriptionId: Int?,
    val customer: String?,
    val phone: String?,
    val address: String?,
    val placeId: Int?,
    val place: String?,
    val cancelledAt: LocalDate?,
    val days: Int?,
    val bucket: String?,
    val overdue: Boolean,
    val ticketId: Int?,
    val technicianId: Int?,
    val technicianName: String?,
    val fieldReportedAt: LocalDateTime?,
    /** True only when the field report lists collected units; a note-only report («No se pudo recoger») is false. */
    val fieldReportHasUnits: Boolean = false,
)

data class PickupList(val total: Int, val overdue: Int, val items: List<PickupRow>)

data class PickupUnit(
    val itemId: Long,
    val type: String?,
    val brand: String?,
    val model: String?,
    val identifier: String?,
    val condition: ItemCondition?,
    val status: String?,
)

data class FieldReport(
    val items: List<RetiredReport>,
    val note: String?,
    val reportedAt: LocalDateTime?,
    val reportedByName: String?,
)

data class PickupTicket(
    val ticketId: Int,
    val ticketStatus: String?,
    val subscriptionId: Int?,
    val customer: String?,
    val phone: String?,
    val address: String?,
    val place: String?,
    val technicianId: Int?,
    val technicianName: String?,
    val createdAt: LocalDateTime?,
    val closedAt: LocalDateTime?,
    val outcome: String?,
    val units: List<PickupUnit>,
    val fieldReport: FieldReport?,
    /** When the service was cancelled; null from a Core that does not send it yet. */
    val cancelledAt: LocalDateTime? = null,
    /** True when the Core had no cancellation date and [cancelledAt] is the ticket's creation. */
    val cancelledAtFromTicket: Boolean = false,
)

/** What the technician found on site: units collected (any text identifier) and/or a note. */
data class FieldReportInput(val items: List<RetiredReport>, val note: String? = null)
