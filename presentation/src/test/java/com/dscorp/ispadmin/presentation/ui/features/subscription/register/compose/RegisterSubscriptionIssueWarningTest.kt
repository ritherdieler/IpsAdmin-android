package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.domain.model.CatalogCoreDevice
import com.dscorp.ispadmin.domain.model.CatalogNapBox
import com.dscorp.ispadmin.domain.model.CatalogOnu
import com.dscorp.ispadmin.domain.model.CatalogPlan
import com.dscorp.ispadmin.domain.model.InstallationOrder
import com.dscorp.ispadmin.domain.model.InstallationType
import com.dscorp.ispadmin.domain.model.NapBoxResponse
import com.dscorp.ispadmin.domain.model.Onu
import com.dscorp.ispadmin.domain.model.Place
import com.dscorp.ispadmin.domain.model.PlanResponse
import com.dscorp.ispadmin.domain.model.RegistrationCatalog
import com.dscorp.ispadmin.domain.model.Subscription
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.model.inventory.InventoryResult
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.domain.model.inventory.IssueSummary
import com.dscorp.ispadmin.domain.usecase.InstallationOrderUseCase
import com.dscorp.ispadmin.domain.usecase.catalog.GetRegistrationCatalogUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetAvailableOnuListUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetNearNapBoxesUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetPlaceFromLocationUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetUserSessionUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.PollRegistrationProgressUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.RegisterSubscriptionResult
import com.dscorp.ispadmin.domain.usecase.subscription.RegisterSubscriptionUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.RetryTr069ProvisioningUseCase
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionIntent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** The optional «order without a warehouse issue» warning before registering (and so closing) an order. */
@OptIn(ExperimentalCoroutinesApi::class)
class RegisterSubscriptionIssueWarningTest {

    private val dispatcher = StandardTestDispatcher()
    private val orderId = 99
    private val nap = NapBoxResponse(id = "n1", placeName = "P1", placeId = 1)
    private val onu = Onu("b", "olt", "1", "t", "type", "pon", "p", "sn1")
    private val plan = PlanResponse(
        id = "p1", name = "Plan", price = 10.0, downloadSpeed = "100", uploadSpeed = "100", type = InstallationType.FIBER,
    )

    private lateinit var registerUseCase: RegisterSubscriptionUseCase
    private lateinit var inventory: InventoryRepository
    private lateinit var enabled: MutableStateFlow<Boolean>
    private lateinit var photo: File
    private lateinit var observability: com.dscorp.ispadmin.observability.ObservabilityClient

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        photo = File.createTempFile("facade_issue_warning", ".jpg")
        registerUseCase = mockk()
        observability = mockk(relaxed = true)
        coEvery { registerUseCase(any(), any(), facadePhotoFile = any()) } returns
            Result.success(RegisterSubscriptionResult.Registered(Subscription(subscriptionId = 1, firstName = "A", lastName = "B")))
        enabled = MutableStateFlow(true)
        inventory = mockk()
        coEvery { inventory.isInventoryEnabled() } returns enabled
        coEvery { inventory.getIssues(any(), orderId) } returns InventoryResult.Success(emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun summary(status: IssueStatus) = IssueSummary(
        id = 1, code = "S-0001", status = status, origin = null, customerName = null, placeName = null,
        technicianName = null, requestedAt = null, deliveredAt = null, lineCount = 1, overdueDays = null,
    )

    private suspend fun readyViewModel(withOrder: Boolean = true, repository: InventoryRepository? = inventory): RegisterSubscriptionComposeViewModel {
        val catalogUseCase = mockk<GetRegistrationCatalogUseCase>()
        coEvery { catalogUseCase() } returns Result.success(
            RegistrationCatalog(
                plans = listOf(CatalogPlan("p1", "Plan", 10.0, "100", "100", "FIBER")),
                places = emptyList(),
                napBoxes = listOf(CatalogNapBox(id = "n1", placeName = "P1", placeId = 1)),
                onus = listOf(CatalogOnu("sn1", "b", "olt", "1", "t", "type", "pon", "p")),
                coreDevices = listOf(CatalogCoreDevice(id = 10, name = "Core-A", disabled = false)),
            )
        )
        val onuList = mockk<GetAvailableOnuListUseCase>()
        coEvery { onuList() } returns Result.success(emptyList())
        val session = mockk<GetUserSessionUseCase>()
        coEvery { session() } returns Result.success(
            User(id = 1, name = "T", lastName = "U")
        )
        val orders = mockk<InstallationOrderUseCase>(relaxed = true)
        coEvery { orders.getInstallationOrderByIdResult(orderId) } returns Result.success(
            InstallationOrder(
                id = orderId, customerFirstName = "Ana", customerLastName = "Lopez", customerAddress = "Av 1",
                customerPhone = "999999999", customerDni = "12345678", place = Place(id = "1", name = "P"),
            )
        )
        val poll = mockk<PollRegistrationProgressUseCase>()
        coEvery { poll(any(), any()) } coAnswers { kotlinx.coroutines.awaitCancellation() }
        val viewModel = RegisterSubscriptionComposeViewModel(
            getAvailableOnuListUseCase = onuList,
            getRegistrationCatalogUseCase = catalogUseCase,
            getPlaceFromLocationUseCase = mockk<GetPlaceFromLocationUseCase>(),
            registerSubscriptionUseCase = registerUseCase,
            getUserSessionUseCase = session,
            getNearNapBoxesUseCase = mockk<GetNearNapBoxesUseCase>(),
            installationOrderUseCase = orders,
            retryTr069ProvisioningUseCase = mockk<RetryTr069ProvisioningUseCase>(),
            pollRegistrationProgressUseCase = poll,
            observabilityClient = observability,
            mainImmediate = dispatcher,
            inventoryRepository = repository,
        )
        viewModel.loadScreenData(if (withOrder) orderId else null)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onIntent(RegisterSubscriptionIntent.FirstNameChanged("Juan"))
        viewModel.onIntent(RegisterSubscriptionIntent.LastNameChanged("Perez"))
        viewModel.onIntent(RegisterSubscriptionIntent.DniChanged("12345678"))
        viewModel.onIntent(RegisterSubscriptionIntent.AddressChanged("Calle larga 12345"))
        viewModel.onIntent(RegisterSubscriptionIntent.PhoneChanged("987654321"))
        viewModel.onIntent(RegisterSubscriptionIntent.PlanSelected(plan))
        viewModel.onIntent(RegisterSubscriptionIntent.PlaceSelected(Place(id = "1", name = "P")))
        viewModel.onIntent(RegisterSubscriptionIntent.NapBoxSelected(nap))
        viewModel.onIntent(RegisterSubscriptionIntent.OnuSelected(onu))
        viewModel.onIntent(RegisterSubscriptionIntent.WifiSsid24Changed("CasaFibra24"))
        viewModel.onIntent(RegisterSubscriptionIntent.WifiPassword24Changed("clave24xx"))
        viewModel.onLocationChanged(com.google.android.gms.maps.model.LatLng(-12.0, -77.0))
        return viewModel
    }

    private fun submitCalls(expectedOrderId: Int? = orderId) =
        coVerify(exactly = 1) { registerUseCase(any(), expectedOrderId, facadePhotoFile = photo) }
    private fun noSubmit() = coVerify(exactly = 0) { registerUseCase(any(), any(), facadePhotoFile = any()) }
    private fun registerClicks() = coVerify(exactly = 1) {
        observability.addBreadcrumb(any(), "subscription.register_click", any())
    }

    @Test
    fun warnsWhenNoIssue() = runTest(dispatcher) {
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showNoIssueWarning)
        noSubmit()
    }

    @Test
    fun warnsWhenOnlyRejectedOrCancelledIssues() = runTest(dispatcher) {
        coEvery { inventory.getIssues(any(), orderId) } returns
            InventoryResult.Success(listOf(summary(IssueStatus.REJECTED), summary(IssueStatus.CANCELLED)))
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showNoIssueWarning)
    }

    @Test
    fun noWarningWhenOrderHasIssue() = runTest(dispatcher) {
        coEvery { inventory.getIssues(any(), orderId) } returns InventoryResult.Success(listOf(summary(IssueStatus.DELIVERED)))
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
    }

    @Test
    fun closesAnyway() = runTest(dispatcher) {
        val viewModel = readyViewModel()
        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        viewModel.onIntent(RegisterSubscriptionIntent.ConfirmCloseWithoutIssue)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
    }

    @Test
    fun backSendsNothing() = runTest(dispatcher) {
        val viewModel = readyViewModel()
        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        viewModel.onIntent(RegisterSubscriptionIntent.DismissCloseWithoutIssue)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        noSubmit()
    }

    @Test
    fun noWarningWhenModuleOff() = runTest(dispatcher) {
        coEvery { inventory.getIssues(any(), orderId) } returns InventoryResult.ModuleOff
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
    }

    @Test
    fun noWarningWhenInventoryDisabled() = runTest(dispatcher) {
        enabled.value = false
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
        coVerify(exactly = 0) { inventory.getIssues(any(), any()) }
    }

    @Test
    fun noWarningWhenLookupFails() = runTest(dispatcher) {
        coEvery { inventory.getIssues(any(), orderId) } returns InventoryResult.Failure("Sin conexión")
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
    }

    @Test
    fun noWarningWhenLookupThrows() = runTest(dispatcher) {
        coEvery { inventory.getIssues(any(), orderId) } throws java.io.IOException("offline")
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
    }

    @Test
    fun noWarningWhenLookupTimesOut() = runTest(dispatcher) {
        coEvery { inventory.getIssues(any(), orderId) } coAnswers { CompletableDeferred<Nothing>().await() }
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
    }

    @Test
    fun noWarningWithoutOrderId() = runTest(dispatcher) {
        val viewModel = readyViewModel(withOrder = false)

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNoIssueWarning)
        submitCalls(expectedOrderId = null)
        coVerify(exactly = 0) { inventory.getIssues(any(), any()) }
    }

    @Test
    fun noWarningWithoutRepository() = runTest(dispatcher) {
        val viewModel = readyViewModel(repository = null)

        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.showNoIssueWarning)
        submitCalls()
        registerClicks()
    }

    @Test
    fun overlayShowsWhileLookingUpAndDropsWhenWarning() = runTest(dispatcher) {
        val gate = CompletableDeferred<InventoryResult<List<IssueSummary>>>()
        coEvery { inventory.getIssues(any(), orderId) } coAnswers { gate.await() }
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        dispatcher.scheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isRegistering)

        gate.complete(InventoryResult.Success(emptyList()))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isRegistering)
        assertTrue(viewModel.uiState.value.showNoIssueWarning)
    }

    @Test
    fun doubleTapDuringLookupLooksUpAndSubmitsOnce() = runTest(dispatcher) {
        val gate = CompletableDeferred<InventoryResult<List<IssueSummary>>>()
        coEvery { inventory.getIssues(any(), orderId) } coAnswers { gate.await() }
        val viewModel = readyViewModel()

        viewModel.saveSubscription(photo)
        dispatcher.scheduler.runCurrent()
        viewModel.saveSubscription(photo)
        gate.complete(InventoryResult.Success(listOf(summary(IssueStatus.DELIVERED))))
        advanceUntilIdle()

        coVerify(exactly = 1) { inventory.getIssues(any(), orderId) }
        submitCalls()
    }

    @Test
    fun doubleCloseAnywaySubmitsOnce() = runTest(dispatcher) {
        val viewModel = readyViewModel()
        viewModel.saveSubscription(photo)
        advanceUntilIdle()

        viewModel.onIntent(RegisterSubscriptionIntent.ConfirmCloseWithoutIssue)
        viewModel.onIntent(RegisterSubscriptionIntent.ConfirmCloseWithoutIssue)
        advanceUntilIdle()

        submitCalls()
        registerClicks()
    }
}
