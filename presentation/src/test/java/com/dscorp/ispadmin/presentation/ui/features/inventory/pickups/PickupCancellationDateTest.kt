package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import com.dscorp.ispadmin.data.datasource.remote.PickupTicketDto
import com.dscorp.ispadmin.data.repository.toDomain
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pickup ticket says when the service was cancelled, not when the warehouse opened the ticket. */
class PickupCancellationDateTest {
    private val today = LocalDate.of(2026, 12, 21)
    private val created = LocalDateTime.of(2026, 12, 20, 1, 33)
    private val cancelled = LocalDateTime.of(2026, 12, 11, 9, 42)

    @Test
    fun subtitleCountsDaysFromTheCancellation() {
        val t = ticket().copy(createdAt = created, cancelledAt = cancelled)
        assertEquals("#1544 · dada de baja hace 10 días", pickupSubtitle(t, today))
    }

    @Test
    fun footerNamesTheCancellationDay() {
        val t = ticket().copy(createdAt = created, cancelledAt = cancelled)
        assertEquals(
            "Ticket T-3415 · creado automáticamente tras la baja del 11 dic 2026. $PICKUP_TICKET_FOOTER",
            pickupFooter(t),
        )
    }

    @Test
    fun withoutACancellationDateTheTicketDateStays() {
        val t = ticket().copy(createdAt = created, cancelledAt = created, cancelledAtFromTicket = true)
        assertEquals("#1544 · dada de baja hace 1 día", pickupSubtitle(t, today))
        assertEquals("Ticket T-3415 · creado automáticamente tras la baja del 20 dic 2026. $PICKUP_TICKET_FOOTER", pickupFooter(t))
    }

    @Test
    fun anOlderCoreWithoutTheFieldFallsBackToTheTicketDate() {
        val t = ticket().copy(createdAt = created, cancelledAt = null)
        assertEquals("#1544 · dada de baja hace 1 día", pickupSubtitle(t, today))
    }

    @Test
    fun noDateAtAllShowsOnlyTheSubscription() {
        assertEquals("#1544", pickupSubtitle(ticket(), today))
        assertEquals("Ticket T-3415. $PICKUP_TICKET_FOOTER", pickupFooter(ticket()))
    }

    @Test
    fun theCoreFieldsReachTheDomain() {
        val real = PickupTicketDto(ticketId = 1, createdAt = created, cancelledAt = cancelled, cancelledAtFromTicket = false).toDomain()
        assertEquals(cancelled, real.cancelledAt)
        assertFalse(real.cancelledAtFromTicket)

        val fallback = PickupTicketDto(ticketId = 1, createdAt = created, cancelledAt = created, cancelledAtFromTicket = true).toDomain()
        assertTrue(fallback.cancelledAtFromTicket)
    }
}
