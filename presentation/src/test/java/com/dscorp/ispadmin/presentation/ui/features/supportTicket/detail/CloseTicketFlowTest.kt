package com.dscorp.ispadmin.presentation.ui.features.supportTicket.detail

import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.observability.ObservabilityClient
import com.dscorp.ispadmin.observability.WorkflowStatus
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File

/** «ticket.cerrar»: closing a ticket with the signed order, joined to ticket.crear by the ticket id. */
@OptIn(ExperimentalCoroutinesApi::class)
class CloseTicketFlowTest {

    private val dispatcher = StandardTestDispatcher()
    private val gateway = mockk<CloseTicketGateway>()
    private val observability = mockk<ObservabilityClient>(relaxed = true)
    private val photo = File("orden.jpg")
    private lateinit var viewModel: CloseTicketViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { gateway.currentUser() } returns User(id = 4, name = "Diego")
        coEvery { gateway.ticket(3606) } throws IllegalStateException("not needed")
        every { observability.startWorkflow(any(), any(), any(), any(), any()) } returns "wf-c"
        viewModel = CloseTicketViewModel(gateway, mainImmediate = dispatcher, observability = observability)
        viewModel.onIntent(CloseTicketIntent.Load(3606))
        viewModel.onIntent(CloseTicketIntent.PhotoTaken(photo))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a closed ticket ends success with the ticket id as correlationId`() = runTest(dispatcher) {
        coEvery { gateway.close(3606, 4, photo) } returns Unit

        viewModel.onIntent(CloseTicketIntent.Submit)
        advanceUntilIdle()

        verify { observability.startWorkflow("ticket.cerrar", "support_ticket", mapOf("feature" to "support_ticket"), null, "3606") }
        verifyOrder {
            observability.recordWorkflowStep("wf-c", "cerrar_ticket", any(), WorkflowStatus.SUCCESS)
            observability.endWorkflow(WorkflowStatus.SUCCESS, any(), any(), "wf-c", null, null)
        }
    }

    @Test
    fun `a close the Core refuses ends failed`() = runTest(dispatcher) {
        coEvery { gateway.close(3606, 4, photo) } throws java.io.IOException("upload")

        viewModel.onIntent(CloseTicketIntent.Submit)
        advanceUntilIdle()

        verify { observability.recordWorkflowStep("wf-c", "cerrar_ticket", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-c", "IOException", null) }
    }
}
