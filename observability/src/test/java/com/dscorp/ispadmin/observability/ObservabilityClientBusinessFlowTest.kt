package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

/** Business flows per the client contract: correlationId, steps as `log` events, durations. */
@OptIn(ExperimentalCoroutinesApi::class)
class ObservabilityClientBusinessFlowTest {

    private lateinit var store: InMemoryEventStore
    private lateinit var client: ObservabilityClient
    private val gson = Gson()

    @Before
    fun setUp() {
        store = InMemoryEventStore()
        val appInfo = object : ObsAppInfo {
            override fun environment() = "dev"
            override fun release() = "1.0.0 (1)"
            override fun versionName() = "1.0.0"
            override fun versionCode() = 1
            override fun flavor() = "dev"
        }
        client = ObservabilityClient(
            api = mockk(relaxed = true),
            queue = store,
            contextProvider = ObservabilityContextProvider(appInfo, ObsUserProvider { null }),
            gson = gson,
            apiKey = "",
            workScheduler = ObservabilityFlushScheduler { },
            config = ObservabilityConfig(apiKey = "", sanitizePayloads = true),
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher())
        )
    }

    @Test
    fun `startWorkflow sends the business id as correlationId`() {
        client.startWorkflow("pago.cobrar", "payment", correlationId = "42")

        assertThat(events().single().correlationId).isEqualTo("42")
    }

    @Test
    fun `endWorkflow carries correlationId, total duration and errorCode in context`() {
        val id = client.startWorkflow("pago.cobrar", "payment", correlationId = "42")
        store.clear()

        client.endWorkflow(WorkflowStatus.FAILED, reason = "rejected", workflowId = id, errorCode = "core_409")

        val end = events().single()
        assertThat(end.eventType).isEqualTo("workflow_end")
        assertThat(end.correlationId).isEqualTo("42")
        assertThat(end.durationMs).isNotNull()
        assertThat(end.durationMs!!).isAtLeast(0L)
        assertThat(end.context?.get("errorCode")).isEqualTo("core_409")
        assertThat(end.tags?.get(ObsWorkflowTags.STATUS)).isEqualTo("failed")
        assertThat(end.errorType).isNull()
    }

    @Test
    fun `endWorkflow can give the business id known only at the end`() {
        val id = client.startWorkflow("ticket.crear", "support_ticket")
        store.clear()

        client.endWorkflow(WorkflowStatus.SUCCESS, workflowId = id, correlationId = "3613")

        assertThat(events().single().correlationId).isEqualTo("3613")
    }

    @Test
    fun `endWorkflow with another workflowId leaves the active flow open`() {
        val id = client.startWorkflow("servicio.restablecer", "service")
        store.clear()

        client.endWorkflow(WorkflowStatus.SUCCESS, workflowId = "other")

        assertThat(events()).isEmpty()
        assertThat(client.currentWorkflowId()).isEqualTo(id)
    }

    @Test
    fun `recordWorkflowStep sends an info log with action, duration and step status`() {
        val id = client.startWorkflow("pago.cobrar", "payment", correlationId = "42")
        store.clear()

        client.recordWorkflowStep(id, action = "registrar_cobro", durationMs = 120, status = WorkflowStatus.FAILED)

        val step = events().single()
        assertThat(step.eventType).isEqualTo("log")
        assertThat(step.severity).isEqualTo("info")
        assertThat(step.durationMs).isEqualTo(120L)
        assertThat(step.correlationId).isEqualTo("42")
        assertThat(step.tags?.get("action")).isEqualTo("registrar_cobro")
        assertThat(step.tags?.get(ObsWorkflowTags.STEP_STATUS)).isEqualTo("failed")
        assertThat(step.tags?.get(ObsWorkflowTags.ID)).isEqualTo(id)
        assertThat(step.errorType).isNull()
    }

    @Test
    fun `recordWorkflowStep of a flow that is no longer active sends nothing`() {
        client.startWorkflow("pago.cobrar", "payment")
        store.clear()

        client.recordWorkflowStep("stale", action = "registrar_cobro", durationMs = 1, status = WorkflowStatus.SUCCESS)

        assertThat(events()).isEmpty()
    }

    @Test
    fun `timedWorkflowStep records success and returns the result`() {
        val id = client.startWorkflow("ticket.cerrar", "support_ticket")
        store.clear()

        val result = client.timedWorkflowStep(id, "cerrar_ticket") { "ok" }

        assertThat(result).isEqualTo("ok")
        val step = events().single()
        assertThat(step.tags?.get("action")).isEqualTo("cerrar_ticket")
        assertThat(step.tags?.get(ObsWorkflowTags.STEP_STATUS)).isEqualTo("success")
        assertThat(step.durationMs).isNotNull()
    }

    @Test
    fun `timedWorkflowStep marks a failed result and a thrown error as failed`() {
        val id = client.startWorkflow("servicio.restablecer", "service")
        store.clear()

        client.timedWorkflowStep(id, "restablecer_internet", isFailure = { r: Result<Unit> -> r.isFailure }) {
            Result.failure(IllegalStateException())
        }
        assertThrows(IllegalStateException::class.java) {
            client.timedWorkflowStep(id, "otro_paso") { throw IllegalStateException() }
        }

        assertThat(events().map { it.tags?.get(ObsWorkflowTags.STEP_STATUS) }).containsExactly("failed", "failed")
    }

    @Test
    fun `timedWorkflowStep does not record a cancelled step`() {
        val id = client.startWorkflow("acceso.migrar_pppoe", "access_migration")
        store.clear()

        assertThrows(CancellationException::class.java) {
            client.timedWorkflowStep(id, "esperar_migracion") { throw CancellationException("left") }
        }

        assertThat(events()).isEmpty()
    }

    private fun events(): List<ObsEventDto> =
        store.readAll().map { gson.fromJson(it, ObsEventDto::class.java) }
}
