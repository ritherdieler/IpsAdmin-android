package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class ObsFlowRunTest {

    private val client = mockk<ObservabilityClient>(relaxed = true)

    @Test
    fun `start opens the flow with the business id and closes only its own run once`() {
        every { client.startWorkflow("ticket.cerrar", "support_ticket", mapOf("feature" to "support_ticket"), null, "15") } returns "wf-9"

        val run = ObsFlowRun.start(client, "ticket.cerrar", "support_ticket", correlationId = "15")
        val value = run.step("cerrar_ticket") { 3 }
        run.end(WorkflowStatus.SUCCESS)
        run.end(WorkflowStatus.FAILED)

        assertThat(value).isEqualTo(3)
        verify { client.recordWorkflowStep("wf-9", "cerrar_ticket", any(), WorkflowStatus.SUCCESS) }
        verify(exactly = 1) { client.endWorkflow(any(), any(), any(), "wf-9", any(), any()) }
        verify { client.endWorkflow(WorkflowStatus.SUCCESS, null, emptyMap(), "wf-9", null, null) }
    }

    @Test
    fun `without a client the run only executes its steps`() {
        val run = ObsFlowRun.start(null, "pago.cobrar", "payment")

        assertThat(run.step("registrar_cobro") { "ok" }).isEqualTo("ok")
        run.end(WorkflowStatus.SUCCESS)
    }

    @Test
    fun `end passes the business id known only at the end`() {
        every { client.startWorkflow(any(), any(), any(), any(), any()) } returns "wf-3"

        ObsFlowRun.start(client, "ticket.crear", "support_ticket").end(WorkflowStatus.SUCCESS, correlationId = "3613")

        verify { client.endWorkflow(WorkflowStatus.SUCCESS, null, emptyMap(), "wf-3", null, "3613") }
    }
}
