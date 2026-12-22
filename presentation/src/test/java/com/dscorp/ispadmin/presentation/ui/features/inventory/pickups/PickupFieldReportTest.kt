package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import com.dscorp.ispadmin.domain.model.inventory.FieldReport
import com.dscorp.ispadmin.domain.model.inventory.ItemCondition
import com.dscorp.ispadmin.domain.model.inventory.RetiredReport
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PickupFieldReportTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val at = LocalDateTime.of(2026, 12, 20, 1, 30)

    private fun report(items: List<RetiredReport> = emptyList(), note: String? = null) =
        FieldReport(items = items, note = note, reportedAt = at, reportedByName = "Luis")

    private val collected = listOf(RetiredReport("VSOL0031B9C4", ItemCondition.GOOD, true))

    @Test
    fun noReportIsNotRegistered() {
        assertFalse(ticket().hasCollectedUnits())
        assertEquals(PICKUP_REGISTER, registerLabel(ticket()))
    }

    @Test
    fun noteOnlyReportIsNotARegisteredPickup() {
        val t = ticket().copy(fieldReport = report(note = "El cliente no estaba en casa"))
        assertFalse(t.hasCollectedUnits())
        assertEquals(PICKUP_REGISTER, registerLabel(t))
    }

    @Test
    fun reportWithUnitsIsRegisteredAndOffersToRegisterAgain() {
        val t = ticket().copy(fieldReport = report(items = collected))
        assertTrue(t.hasCollectedUnits())
        assertEquals(PICKUP_REGISTER_AGAIN, registerLabel(t))
    }

    @Test
    fun noteOnlyReportShowsNotCollectedWithWhenWhoAndNote() {
        val t = ticket().copy(fieldReport = report(note = "  El cliente no estaba en casa "))
        assertEquals(FieldNote(PICKUP_NOT_COLLECTED, "Hoy 1:30 a. m. · Luis", "El cliente no estaba en casa"), fieldNote(t, today))
    }

    @Test
    fun noteNextToCollectedUnitsIsTheTechniciansNote() {
        val t = ticket().copy(fieldReport = report(items = collected, note = "Faltó el cargador del decodificador"))
        assertEquals(FieldNote(FIELD_NOTE_TITLE, "Hoy 1:30 a. m. · Luis", "Faltó el cargador del decodificador"), fieldNote(t, today))
    }

    @Test
    fun noNoteNoLine() {
        assertNull(fieldNote(ticket(), today))
        assertNull(fieldNote(ticket().copy(fieldReport = report(items = collected, note = "  ")), today))
    }

    @Test
    fun aGroupWithANoteOnlyReportIsNotRegistered() {
        assertFalse(groupPickups(listOf(row(1, 10, 5, noteOnly = true))).single().reported)
        assertTrue(groupPickups(listOf(row(1, 10, 5, reported = true))).single().reported)
        assertFalse(groupPickups(listOf(row(1, 10, 5, reported = true), row(2, 10, 5, noteOnly = true))).single().reported)
    }
}
