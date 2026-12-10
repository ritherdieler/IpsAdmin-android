package com.dscorp.ispadmin.presentation.ui.features.subscriptiondetail.accessmigration

import com.dscorp.ispadmin.domain.model.AccessMigrationProgress
import com.dscorp.ispadmin.domain.model.AccessMigrationStage
import com.dscorp.ispadmin.domain.model.InstallationType
import com.dscorp.ispadmin.domain.repository.AccessMigrationRepository
import com.dscorp.ispadmin.domain.usecase.subscription.PollAccessMigrationUseCase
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

/** «acceso.migrar_pppoe»: moving a fiber subscription from static IP to PPPoE. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccessMigrationFlowTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<AccessMigrationRepository>()
    private val observability = mockk<ObservabilityClient>(relaxed = true)
    private lateinit var viewModel: AccessMigrationViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { observability.startWorkflow(any(), any(), any(), any(), any()) } returns "wf-m"
        viewModel = AccessMigrationViewModel(
            repository = repository,
            pollAccessMigrationUseCase = PollAccessMigrationUseCase(
                accessMigrationRepository = repository,
                delayMs = 1L,
                timeoutMs = 50L,
                clock = { dispatcher.scheduler.currentTime },
            ),
            mainImmediate = dispatcher,
            observability = observability,
        )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a finished migration ends success with the subscription id as correlationId`() = runTest(dispatcher) {
        coEvery { repository.startMigration(10) } returns progress(AccessMigrationStage.OLT_READY)
        coEvery { repository.getProgress(10) } returns progress(AccessMigrationStage.DONE, done = true)

        migrate()

        verify { observability.startWorkflow("acceso.migrar_pppoe", "access_migration", mapOf("feature" to "access_migration"), null, "10") }
        verifyOrder {
            observability.recordWorkflowStep("wf-m", "iniciar_migracion", any(), WorkflowStatus.SUCCESS)
            observability.recordWorkflowStep("wf-m", "esperar_migracion", any(), WorkflowStatus.SUCCESS)
            observability.endWorkflow(WorkflowStatus.SUCCESS, any(), mapOf("stage" to "DONE"), "wf-m", null, null)
        }
    }

    @Test
    fun `a migration the Core reverts ends failed with the stage as errorCode`() = runTest(dispatcher) {
        coEvery { repository.startMigration(10) } returns progress(AccessMigrationStage.OLT_READY)
        coEvery { repository.getProgress(10) } returns progress(AccessMigrationStage.FAILED_STRANDED)

        migrate()

        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), mapOf("stage" to "FAILED_STRANDED"), "wf-m", "failed_stranded", null) }
    }

    @Test
    fun `a migration that leaves the customer without service reports an error so an issue opens`() = runTest(dispatcher) {
        coEvery { repository.startMigration(10) } returns progress(AccessMigrationStage.OLT_READY)
        coEvery { repository.getProgress(10) } returns progress(AccessMigrationStage.FAILED_STRANDED)

        migrate()

        verify(exactly = 1) {
            observability.reportError(
                match { it is AccessMigrationStrandedException },
                "Access migration left the customer without service",
                "error",
                mapOf("action" to "acceso.migrar_pppoe", "subscriptionId" to "10", "stage" to "FAILED_STRANDED"),
            )
        }
    }

    @Test
    fun `a migration the Core reverts opens no issue`() = runTest(dispatcher) {
        coEvery { repository.startMigration(10) } returns progress(AccessMigrationStage.OLT_READY)
        coEvery { repository.getProgress(10) } returns progress(AccessMigrationStage.FAILED_REVERTED)

        migrate()

        verify(exactly = 0) { observability.reportError(any(), any(), any(), any()) }
    }

    @Test
    fun `a migration the Core does not start ends failed without polling`() = runTest(dispatcher) {
        coEvery { repository.startMigration(10) } throws java.io.IOException("timeout")

        migrate()

        verify { observability.recordWorkflowStep("wf-m", "iniciar_migracion", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-m", "IOException", null) }
        verify(exactly = 0) { observability.recordWorkflowStep(any(), "esperar_migracion", any(), any()) }
    }

    @Test
    fun `polling that times out ends failed`() = runTest(dispatcher) {
        coEvery { repository.startMigration(10) } returns progress(AccessMigrationStage.OLT_READY)
        coEvery { repository.getProgress(10) } returns progress(AccessMigrationStage.SECRET_READY)

        migrate()

        verify { observability.recordWorkflowStep("wf-m", "esperar_migracion", any(), WorkflowStatus.FAILED) }
        verify { observability.endWorkflow(WorkflowStatus.FAILED, any(), any(), "wf-m", "IllegalStateException", null) }
    }

    private fun TestScope.migrate() {
        viewModel.onIntent(
            AccessMigrationIntent.Bind(
                subscriptionId = 10,
                accessMode = "STATIC_IP",
                ip = "10.11.1.40",
                migrationStage = "ELIGIBLE",
                installationType = InstallationType.FIBER,
            )
        )
        viewModel.onIntent(AccessMigrationIntent.StartMigration)
        advanceUntilIdle()
    }

    private fun progress(stage: AccessMigrationStage, done: Boolean = false) =
        AccessMigrationProgress(subscriptionId = 10, stage = stage, done = done)
}
