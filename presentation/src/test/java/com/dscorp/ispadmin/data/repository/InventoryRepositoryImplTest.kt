package com.dscorp.ispadmin.data.repository

import com.dscorp.ispadmin.data.datasource.remote.InventoryApiService
import com.dscorp.ispadmin.di.buildApiGson
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.NewIssue
import com.dscorp.ispadmin.domain.model.inventory.SuggestedLine
import com.dscorp.ispadmin.domain.model.inventory.Tracking
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class InventoryRepositoryImplTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: InventoryRepositoryImpl

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/ispadmin/"))
            .addConverterFactory(GsonConverterFactory.create(buildApiGson()))
            .build()
            .create(InventoryApiService::class.java)
        repository = InventoryRepositoryImpl(api)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(code: Int, body: String) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun mapsIssueDto() = runTest {
        server.enqueue(
            json(
                200,
                """{"id":12,"code":"S-0012","status":"DELIVERED","origin":"Instalación","installationOrderId":55,"assistanceTicketId":null,
                "customerName":"Ana","technicianUserId":7,"requestedAt":"2026-12-18T09:30:00","installedCost":123.45,
                "lines":[{"id":1,"articleId":3,"articleName":"ONU","tracking":"SERIAL","unit":"UNIT","requestedQty":1,"deliveredQty":1,"identifier":"HWTC1"},
                         {"id":2,"articleId":4,"articleName":"Cable","tracking":"QUANTITY","unit":"METER","requestedQty":100.5}],
                "retired":[{"id":9,"identifier":"ZZ1","reportedCondition":"GOOD","reportedWithCharger":true}]}""",
            ),
        )

        val issue = (repository.getIssue(12) as InventoryResult.Success).data

        assertEquals("S-0012", issue.code)
        assertEquals(IssueStatus.DELIVERED, issue.status)
        assertEquals(55, issue.installationOrderId)
        assertNull(issue.assistanceTicketId)
        assertEquals(LocalDateTime.of(2026, 12, 18, 9, 30), issue.requestedAt)
        assertEquals(Tracking.SERIAL, issue.lines[0].tracking)
        assertEquals("HWTC1", issue.lines[0].identifier)
        assertEquals(BigDecimal("100.5"), issue.lines[1].requestedQty)
        assertEquals(true, issue.retired.single().reportedWithCharger)
        assertEquals("/ispadmin/api/inventory/issues/12", server.takeRequest().path)
    }

    @Test
    fun sendsIssueFiltersAndRequestBody() = runTest {
        server.enqueue(json(200, "[]"))
        server.enqueue(json(201, """{"id":1,"code":"S-0001","status":"REQUESTED","lines":[]}"""))

        repository.getIssues(status = "DELIVERED", installationOrderId = 55)
        repository.requestIssue(NewIssue(installationOrderId = 55, lines = listOf(SuggestedLine(3, BigDecimal.ONE))))

        assertEquals("/ispadmin/api/inventory/issues?status=DELIVERED&installationOrderId=55", server.takeRequest().path)
        val post = server.takeRequest()
        assertEquals("POST", post.method)
        assertEquals("""{"installationOrderId":55,"lines":[{"articleId":3,"quantity":1}]}""", post.body.readUtf8())
    }

    @Test
    fun mapsPickupsWithDateAsString() = runTest {
        server.enqueue(
            json(200, """{"total":1,"overdue":1,"items":[{"itemId":5,"article":"ONU","cancelledAt":"2026-11-02","days":46,"overdue":true,"ticketId":88,"technicianId":7}]}"""),
        )

        val list = (repository.getPickups() as InventoryResult.Success).data

        assertEquals(LocalDate.of(2026, 11, 2), list.items.single().cancelledAt)
        assertEquals(88, list.items.single().ticketId)
    }

    @Test
    fun serviceUnavailableIsModuleOff() = runTest {
        server.enqueue(json(503, """{"status":503,"code":"MODULE_DISABLED","module":"inventory","message":"El módulo inventory está desactivado desde el panel de módulos"}"""))

        assertEquals(InventoryResult.ModuleOff, repository.getIssues())
    }

    @Test
    fun otherServerErrorsAreNotModuleOff() = runTest {
        server.enqueue(json(503, """{"status":503,"message":"Service Unavailable"}"""))
        server.enqueue(json(500, """{"status":500,"message":"boom"}"""))

        val first = repository.getIssues()
        val second = repository.getIssues()

        assertTrue(first is InventoryResult.Failure)
        assertEquals(InventoryResult.Failure(INVENTORY_GENERIC_FAILURE_MESSAGE, 500), second)
    }

    @Test
    fun conflictCarriesCoreMessage() = runTest {
        server.enqueue(json(409, """{"status":409,"message":"La orden 55 ya tiene abierta la salida S-0003."}"""))
        server.enqueue(json(400, """{"status":400,"message":"La serie X no se entregó en esta salida."}"""))

        val conflict = repository.requestIssue(NewIssue(installationOrderId = 55, lines = emptyList()))
        val bad = repository.getIssue(1)

        assertEquals(InventoryResult.Failure("La orden 55 ya tiene abierta la salida S-0003.", 409), conflict)
        assertEquals(InventoryResult.Failure("La serie X no se entregó en esta salida.", 400), bad)
    }

    @Test
    fun noNetworkIsFriendlyFailure() = runTest {
        server.shutdown()

        assertEquals(InventoryResult.Failure("Sin conexión. Revisa tu señal e inténtalo de nuevo."), repository.getIssues())
    }

    @Test
    fun capabilitiesResolvedOnlyAfterAnAnsweredRead() = runTest {
        assertFalse(repository.capabilitiesResolved().first())
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        repository.refreshCapabilities()
        assertFalse(repository.capabilitiesResolved().first())
        server.enqueue(json(500, "{}"))
        repository.refreshCapabilities()
        assertFalse(repository.capabilitiesResolved().first())
        server.enqueue(json(200, """{"inventory":{"enabled":false}}"""))
        repository.refreshCapabilities()
        assertTrue(repository.capabilitiesResolved().first())
        assertFalse(firstEnabled())
    }

    @Test
    fun moduleOffMarksCapabilitiesResolved() = runTest {
        val body = """{"status":503,"code":"MODULE_DISABLED","module":"inventory","message":"apagado"}"""
        server.enqueue(json(503, body))
        assertEquals(InventoryResult.ModuleOff, repository.getIssues())
        assertTrue(repository.capabilitiesResolved().first())
        assertFalse(firstEnabled())
    }

    @Test
    fun moduleDisabledOnCapabilitiesReadResolvesOff() = runTest {
        server.enqueue(json(503, """{"status":503,"code":"MODULE_DISABLED","message":"apagado"}"""))
        repository.refreshCapabilities()
        assertTrue(repository.capabilitiesResolved().first())
        assertFalse(firstEnabled())
    }

    @Test
    fun capabilityFalseWhenMissing() = runTest {
        server.enqueue(json(200, """{"netdiag":{"enabled":true}}"""))

        repository.refreshCapabilities()

        assertFalse(firstEnabled())
    }

    @Test
    fun capabilityKeepsLastValueWhenTheServerFails() = runTest {
        server.enqueue(json(200, """{"inventory":{"enabled":true}}"""))
        repository.refreshCapabilities()
        assertTrue(firstEnabled())

        listOf(500, 401, 502).forEach { code ->
            server.enqueue(json(code, "{}"))
            repository.refreshCapabilities()
            assertTrue("HTTP $code", firstEnabled())
        }
        server.enqueue(json(200, """{"inventory":{"enabled":false}}"""))
        repository.refreshCapabilities()
        assertFalse(firstEnabled())
    }

    @Test
    fun capabilityTurnsOffOnModuleDisabledAfterBeingOn() = runTest {
        server.enqueue(json(200, """{"inventory":{"enabled":true}}"""))
        repository.refreshCapabilities()
        server.enqueue(json(503, """{"code":"MODULE_DISABLED"}"""))
        repository.refreshCapabilities()
        assertFalse(firstEnabled())
        assertTrue(repository.capabilitiesResolved().first())
    }

    @Test
    fun capabilityKeepsLastValueWhenThereIsNoNetwork() = runTest {
        server.enqueue(json(200, """{"inventory":{"enabled":true}}"""))
        repository.refreshCapabilities()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        repository.refreshCapabilities()

        assertTrue(firstEnabled())
    }

    @Test
    fun capabilityStartsFalseWhenFirstRefreshHasNoNetwork() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        repository.refreshCapabilities()

        assertFalse(firstEnabled())
    }

    @Test
    fun capabilityStartsFalseAndModuleOffTurnsItOff() = runTest {
        assertFalse(firstEnabled())
        server.enqueue(json(200, """{"inventory":{"enabled":true}}"""))
        repository.refreshCapabilities()
        server.enqueue(json(503, """{"code":"MODULE_DISABLED"}"""))

        repository.getArticles()

        assertFalse(firstEnabled())
    }

    private suspend fun firstEnabled(): Boolean = repository.isInventoryEnabled().first()
}
