package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import com.dscorp.ispadmin.domain.model.inventory.PickupRow
import com.dscorp.ispadmin.domain.model.inventory.PickupTicket
import com.dscorp.ispadmin.domain.model.inventory.PickupUnit

internal fun unit(id: Long, identifier: String?, type: String = "ONU") = PickupUnit(id, type, "VSOL", "V2804", identifier, null, "LOANED")

internal fun ticket(units: List<PickupUnit> = listOf(unit(1, "VSOL0031B9C4")), technicianId: Int? = 7, outcome: String? = null) = PickupTicket(
    ticketId = 3415, ticketStatus = "ASSIGNED", subscriptionId = 1544, customer = "Teresa Benites Cruz", phone = "987654321",
    address = "Calle Lima 301", place = "Casa Blanca", technicianId = technicianId, technicianName = "Luis", createdAt = null,
    closedAt = null, outcome = outcome, units = units, fieldReport = null,
)

/** [reported]: the technician registered the units; [noteOnly]: he only left a note («No se pudo recoger»). */
internal fun row(
    item: Long, ticketId: Int?, days: Int?, technicianId: Int? = 7, customer: String = "Cliente $item", reported: Boolean = false,
    noteOnly: Boolean = false,
) = PickupRow(
    itemId = item, article = "ONU VSOL V2804", identifier = "S$item", subscriptionId = 1, customer = customer, phone = null, address = null,
    placeId = null, place = "Centro", cancelledAt = null, days = days, bucket = null, overdue = (days ?: 0) > 30, ticketId = ticketId,
    technicianId = technicianId, technicianName = null, fieldReportedAt = if (reported || noteOnly) java.time.LocalDateTime.of(2026, 12, 18, 11, 20) else null,
    fieldReportHasUnits = reported,
)
