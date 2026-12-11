package com.dscorp.ispadmin.data.contract

import com.dscorp.ispadmin.data.datasource.remote.HomeSummaryResponse
import com.dscorp.ispadmin.data.datasource.remote.auth.RefreshTokenResponse
import com.dscorp.ispadmin.data.model.InstallationOrderDto
import com.dscorp.ispadmin.data.model.InstallationOrderStatus
import com.dscorp.ispadmin.data.model.PageResponse
import com.dscorp.ispadmin.data.response.AssistanceTicketResponse
import com.dscorp.ispadmin.data.response.AssistanceTicketStatus
import com.dscorp.ispadmin.data.utils.HttpCodes
import com.dscorp.ispadmin.di.buildApiGson
import com.dscorp.ispadmin.domain.model.AppVersion
import com.dscorp.ispadmin.domain.model.User
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.TimeZone

/**
 * Reads real staging answers (recorded and sanitized by scripts/record-contract-fixtures.sh) with the
 * models the app uses today. The shared kotlinx.serialization models must read the same files the same way.
 */
class StagingContractTest {

    private val gson: Gson = buildApiGson()

    @Test
    fun `login answer becomes the session user`() {
        val user = gson.fromJson(fixture("login_ok.json"), User::class.java)

        assertEquals(1, user.id)
        assertEquals(User.UserType.ADMIN, user.type)
        assertTrue(user.verified)
        assertEquals("test-accessToken", user.accessToken)
        assertEquals("test-refreshToken", user.refreshToken)
        assertEquals("90000000", user.dni)
        // The Core does not send the password back; the app fills it with the hash it sent.
        assertEquals("", user.password)
    }

    @Test
    fun `wrong credentials come back as 404 without a body`() {
        val statuses: Map<String, Double> =
            gson.fromJson(fixture("http_status.json"), object : TypeToken<Map<String, Double>>() {}.type)

        assertEquals(HttpCodes.NOT_FOUND, statuses.getValue("login_wrong_password").toInt())
        assertEquals("", fixture("login_wrong_password.json"))
    }

    @Test
    fun `version check answer carries the version code and the download link`() {
        val version = gson.fromJson(fixture("check_version.json"), AppVersion::class.java)

        assertEquals(61, version.versionCode)
        assertEquals("2026-08-26T12:59:52.000-05:00", version.releaseDate)
        assertEquals("https://example.com/downloadurl", version.downloadUrl)
    }

    @Test
    fun `token refresh answer carries both tokens`() {
        // The refresh call uses a plain Gson, see provideAuthApiService.
        val refreshed = Gson().fromJson(fixture("token_refresh.json"), RefreshTokenResponse::class.java)

        assertEquals("test-accessToken", refreshed.accessToken)
        assertEquals("test-refreshToken", refreshed.refreshToken)
    }

    @Test
    fun `home summary answer fills every section`() {
        val home = gson.fromJson(fixture("dashboard_home.json"), HomeSummaryResponse::class.java)

        assertEquals("2026-12-11T10:33:04", home.asOf)
        assertEquals("2026-12-04", home.collections.lastWeekDate)
        assertEquals("2026-12-01", home.collections.daily.first().date)
        assertEquals(776, home.subscriptions.active)
        assertEquals(41757.57, home.overdue.amount, 0.001)
        assertEquals(768, home.overdue.count)
        assertEquals("2026-12-16", home.cut.nextCutDate)
        assertFalse(home.cut.automatic)
        assertEquals(0, home.owingTwoMonths.count)
        assertEquals(8, home.tickets.pending)
        assertEquals(1, home.tickets.highPriority)
    }

    @Test
    fun `open tickets are read with their dates and optional fields`() {
        val pending = tickets("tickets_pending.json")
        val assigned = tickets("tickets_assigned.json")

        val first = pending.first()
        assertEquals(3593, first.id)
        assertEquals(AssistanceTicketStatus.PENDING, first.status)
        assertEquals("10.0.0.1", first.ip)
        assertEquals(1048, first.subscriptionId)
        assertEquals(2, first.placeId)
        assertNull(first.assignedAt)
        assertNull(first.origin)
        // 2026-10-19T09:35:03.851-05:00
        assertEquals(1792420503851L, first.createdAt.time)

        val external = assigned.first { it.isExternalCustomer }
        assertEquals(AssistanceTicketStatus.ASSIGNED, external.status)
        assertNull(external.ip)
        assertNull(external.address)
        assertNull(external.subscriptionId)
        assertNotNull(external.assignedAt)
        assertTrue(pending.all { it.category.isNotBlank() && it.priority in setOf("Baja", "Media", "Alta") })
    }

    @Test
    fun `tickets reported from the customer app keep their origin and preferred slot`() {
        val fromApp = tickets("tickets_closed.json").single { it.origin == "APP" }

        assertEquals(AssistanceTicketStatus.CLOSED, fromApp.status)
        assertNotNull(fromApp.preferredSlot)
        assertNotNull(fromApp.closedAt)
    }

    @Test
    fun `a status without tickets is an empty list`() {
        assertEquals(emptyList<AssistanceTicketResponse>(), tickets("tickets_reopen.json"))
        assertEquals(emptyList<AssistanceTicketResponse>(), tickets("tickets_in_progress.json"))
    }

    @Test
    fun `technician orders come as a page with local date times`() {
        val page: PageResponse<InstallationOrderDto> = gson.fromJson(
            fixture("orders_technician.json"),
            object : TypeToken<PageResponse<InstallationOrderDto>>() {}.type,
        )

        val order = page.content.single()
        assertEquals(1L, page.totalElements)
        assertTrue(page.first && page.last)
        assertEquals(InstallationOrderStatus.EN_CURSO, order.status)
        assertEquals(LocalDateTime.of(2026, 3, 10, 4, 0, 0), order.scheduledDate)
        assertEquals(LocalDateTime.of(2026, 3, 11, 9, 44, 30), order.createdAt)
        assertEquals(User.UserType.TECHNICIAN, order.technician?.type)
        assertEquals(240, order.technician?.id)
        assertEquals("2", order.place?.id)
        assertNull(order.place?.latitude)
    }

    private fun tickets(name: String): List<AssistanceTicketResponse> =
        gson.fromJson(fixture(name), object : TypeToken<List<AssistanceTicketResponse>>() {}.type)

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/contracts/$name")) { "missing fixture $name" }.readText()

    private companion object {
        init {
            // Dates in the fixtures carry their own offset; this only keeps failure messages stable.
            TimeZone.setDefault(TimeZone.getTimeZone("America/Lima"))
        }
    }
}
