package com.dscorp.ispadmin.presentation.ui.features.subscriptiondetail.hub

import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.observability.ObservabilityClient
import com.dscorp.ispadmin.observability.WorkflowStatus
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** Business flows of the hub sent to obs-hub: «pago.cobrar» and «servicio.restablecer». */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionHubFlowsTest {

    private val dispatcher = StandardTestDispatcher()
    private val gateway = mockk<SubscriptionHubGateway>()
    private val observability = mockk<ObservabilityClient>(relaxed = true)
    private lateinit var viewModel: SubscriptionHubViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { gateway.subscription(1842) } returns subscription()
        coEvery { gateway.recentPayments(1842, any()) } returns listOf(receipt(2, 200), receipt(1, 100))
        coEvery { gateway.paymentMethods() } returns METHODS
        every { gateway.currentUser() } returns User(id = 7, name = "Rosa", type = User.UserType.SECRETARY)
        every { gateway.lastMethod() } returns null
        every { gateway.rememberMethod(any()) } returns Unit
        coEvery { gateway.pendingProofs(any()) } returns emptyList()
        every { observability.startWorkflow(any(), any(), any(), any(), any()) } returns "wf-1"
        viewModel = SubscriptionHubViewModel(gateway, mainImmediate = dispatcher, observability = observability)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a charge runs as the flow pago cobrar joined by the subscription id`() = runTest(dispatcher) {
        coEvery { gateway.registerCharge(any()) } returns emptyList()
        coEvery { gateway.restoreInternet(1842) } returns Result.success(Unit)
        openChargeWith("Efectivo")

        viewModel.onIntent(SubscriptionHubIntent.SubmitCharge)
        advanceUntilIdle()

        val context = slot<Map<String, Any?>>()
        verify { observability.startWorkflow("pago.cobrar", "payment", capture(context), null, "1842") }
        assertEquals(mapOf("feature" to "payment", "receipts" to 2, "method" to "Efectivo", "withProof" to false, "restoreRequested" to true), context.captured)
        verifyOrder {
            observability.recordWorkflowStep("wf-1", "registrar_cobro", any(), WorkflowStatus.SUCCESS)
            observability.recordWorkflowStep("wf-1", "restablecer_servicio", any(), WorkflowStatus.SUCCESS)
            observability.endWorkflow(WorkflowStatus.SUCCESS, any(), mapOf("restored" to true), "wf-1", null)
        }
    }

    @Test
    fun `a charge Core refuses ends failed with the status as errorCode`() = runTest(dispatcher) {
        coEvery { gateway.registerCharge(any()) } throws CoreRejection(409, "Usa el comprobante pendiente")
        openChargeWith("Efectivo")

        viewModel.onIntent(SubscriptionHubIntent.SubmitCharge)
        advanceUntilIdle()

        verify { observability.recordWorkflowStep("wf-1", "registrar_cobro", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-1", "core_409") }
        verify(exactly = 0) { observability.recordWorkflowStep(any(), "restablecer_servicio", any(), any()) }
    }

    @Test
    fun `a charge that fails without answer ends failed with the error class`() = runTest(dispatcher) {
        coEvery { gateway.registerCharge(any()) } throws java.io.IOException("timeout")
        openChargeWith("Efectivo")

        viewModel.onIntent(SubscriptionHubIntent.SubmitCharge)
        advanceUntilIdle()

        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-1", "IOException") }
        assertFalse(viewModel.uiState.value.charge?.isSubmitting ?: true)
    }

    @Test
    fun `restoring the service runs as the flow servicio restablecer`() = runTest(dispatcher) {
        coEvery { gateway.subscription(1842) } returns subscription(pendingInvoices = 1)
        coEvery { gateway.recentPayments(1842, any()) } returns listOf(receipt(1, 100))
        coEvery { gateway.restoreInternet(1842) } returns Result.success(Unit)
        viewModel.onIntent(SubscriptionHubIntent.Load(1842))
        advanceUntilIdle()

        viewModel.onIntent(SubscriptionHubIntent.RestoreService)
        advanceUntilIdle()

        verify { observability.startWorkflow("servicio.restablecer", "service", mapOf("feature" to "service", "pendingReceipts" to 1), null, "1842") }
        verifyOrder {
            observability.recordWorkflowStep("wf-1", "restablecer_internet", any(), WorkflowStatus.SUCCESS)
            observability.endWorkflow(WorkflowStatus.SUCCESS, any(), any(), "wf-1", null)
        }
    }

    @Test
    fun `a restore the Core refuses ends failed`() = runTest(dispatcher) {
        coEvery { gateway.subscription(1842) } returns subscription(pendingInvoices = 1)
        coEvery { gateway.recentPayments(1842, any()) } returns listOf(receipt(1, 100))
        coEvery { gateway.restoreInternet(1842) } returns Result.failure(IllegalStateException("olt"))
        viewModel.onIntent(SubscriptionHubIntent.Load(1842))
        advanceUntilIdle()

        viewModel.onIntent(SubscriptionHubIntent.RestoreService)
        advanceUntilIdle()

        verify { observability.recordWorkflowStep("wf-1", "restablecer_internet", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-1", "IllegalStateException") }
    }

    @Test
    fun `a restore the rules forbid opens no flow`() = runTest(dispatcher) {
        viewModel.onIntent(SubscriptionHubIntent.Load(1842))
        advanceUntilIdle()

        viewModel.onIntent(SubscriptionHubIntent.RestoreService)
        advanceUntilIdle()

        verify(exactly = 0) { observability.startWorkflow("servicio.restablecer", any(), any(), any(), any()) }
    }

    private fun kotlinx.coroutines.test.TestScope.openChargeWith(method: String) {
        viewModel.onIntent(SubscriptionHubIntent.Load(1842))
        advanceUntilIdle()
        viewModel.onIntent(SubscriptionHubIntent.OpenCharge)
        viewModel.onIntent(SubscriptionHubIntent.MethodSelected(method))
    }
}
