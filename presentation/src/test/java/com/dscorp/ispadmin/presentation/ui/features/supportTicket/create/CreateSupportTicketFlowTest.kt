package com.dscorp.ispadmin.presentation.ui.features.supportTicket.create

import com.dscorp.ispadmin.data.repository.IRepository
import com.dscorp.ispadmin.data.response.AssistanceTicketStatus
import com.dscorp.ispadmin.domain.model.InstallationType
import com.dscorp.ispadmin.domain.model.ServiceStatus
import com.dscorp.ispadmin.domain.model.SubscriptionFastSearchResponse
import com.dscorp.ispadmin.domain.model.SubscriptionResponse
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
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** «ticket.crear»: creating a support ticket as a business flow in obs-hub. */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateSupportTicketFlowTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<IRepository>()
    private val observability = mockk<ObservabilityClient>(relaxed = true)
    private lateinit var viewModel: CreateSupportTicketViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { repository.getPlaces() } returns emptyList()
        coEvery { repository.subscriptionById(10) } returns subscription()
        every { observability.startWorkflow(any(), any(), any(), any(), any()) } returns "wf-t"
        viewModel = CreateSupportTicketViewModel(repository = repository, observabilityClient = observability)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a created ticket ends success with its id as correlationId`() = runTest(dispatcher) {
        coEvery { repository.createTicket(any()) } returns mockk(relaxed = true) { every { id } returns 3613 }
        coEvery { repository.assignSupportTicketToUser(3613, AssistanceTicketStatus.ASSIGNED, 7) } returns mockk(relaxed = true)
        fillValidForm(assignee = 7)

        viewModel.createTicket()
        advanceUntilIdle()

        verify {
            observability.startWorkflow(
                "ticket.crear",
                "support_ticket",
                mapOf("feature" to "support_ticket", "category" to "Otros", "isClient" to true, "subscriptionId" to 10, "withAssignee" to true),
                null,
                null,
            )
        }
        verifyOrder {
            observability.recordWorkflowStep("wf-t", "crear_ticket", any(), WorkflowStatus.SUCCESS)
            observability.recordWorkflowStep("wf-t", "asignar_tecnico", any(), WorkflowStatus.SUCCESS)
            observability.endWorkflow(WorkflowStatus.SUCCESS, any(), mapOf("assigned" to true), "wf-t", null, "3613")
        }
    }

    @Test
    fun `a ticket whose assignment fails still ends success, marked unassigned`() = runTest(dispatcher) {
        coEvery { repository.createTicket(any()) } returns mockk(relaxed = true) { every { id } returns 3613 }
        coEvery { repository.assignSupportTicketToUser(any(), any(), any()) } throws IllegalStateException("500")
        fillValidForm(assignee = 7)

        viewModel.createTicket()
        advanceUntilIdle()

        verify { observability.recordWorkflowStep("wf-t", "asignar_tecnico", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.SUCCESS, any(), mapOf("assigned" to false), "wf-t", null, "3613") }
    }

    @Test
    fun `a ticket the Core does not create ends failed`() = runTest(dispatcher) {
        coEvery { repository.createTicket(any()) } throws java.io.IOException("timeout")
        fillValidForm()

        viewModel.createTicket()
        advanceUntilIdle()

        verify { observability.recordWorkflowStep("wf-t", "crear_ticket", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-t", "IOException", null) }
    }

    @Test
    fun `an invalid form opens no flow`() = runTest(dispatcher) {
        advanceUntilIdle()
        viewModel.createTicket()
        advanceUntilIdle()

        verify(exactly = 0) { observability.startWorkflow(any(), any(), any(), any(), any()) }
    }

    private fun TestScope.fillValidForm(assignee: Int? = null) {
        advanceUntilIdle()
        viewModel.updateSelectedSubscription(SubscriptionFastSearchResponse(id = 10, fullName = "Ana Lopez"))
        advanceUntilIdle()
        viewModel.updateCategory("Otros")
        viewModel.updateDescription("Sin internet")
        viewModel.updateAssignee(assignee)
    }

    private fun subscription() = SubscriptionResponse(
        id = 10,
        firstName = "Juan",
        lastName = "Perez",
        phone = "987654321",
        serviceStatus = ServiceStatus.ACTIVE,
        isMigration = false,
        installationType = InstallationType.FIBER,
        email = null,
        pendingInvoiceQuantity = 0,
        antiquityInMonths = 0,
        qualification = 0,
        ics = 0,
        totalDebt = 0.0,
        lastPaymentDate = null
    )
}
