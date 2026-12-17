package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import com.dscorp.ispadmin.domain.model.CatalogCoreDevice
import com.dscorp.ispadmin.domain.model.CatalogPlan
import com.dscorp.ispadmin.domain.model.CustomerDetail
import com.dscorp.ispadmin.domain.model.CustomerServiceSummary
import com.dscorp.ispadmin.domain.model.RegistrationCatalog
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.repository.SubscriptionActionsRepository
import com.dscorp.ispadmin.domain.usecase.InstallationOrderUseCase
import com.dscorp.ispadmin.domain.usecase.catalog.GetRegistrationCatalogUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetAvailableOnuListUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetNearNapBoxesUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetPlaceFromLocationUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.GetUserSessionUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.PollRegistrationProgressUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.RegisterSubscriptionUseCase
import com.dscorp.ispadmin.domain.usecase.subscription.RetryTr069ProvisioningUseCase
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelCatalogStatus
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelOption
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.FormFieldKey
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionIntent
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RegisterAcquisitionChannelViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val actions = mockk<SubscriptionActionsRepository>()
    private val channels = listOf(ChannelOption("REFERRAL", "Referido por un cliente"), ChannelOption("PHONE_CALL", "Llamada directa"))
    private val rosa = ReferrerOption(40, "Rosa Quispe", "DNI ···3388 · La Villa · Activa")

    private class Gateway(private val answer: () -> List<ChannelOption>) : AcquisitionChannelGateway {
        override suspend fun channels() = answer()
        override suspend fun searchReferrers(query: String) = emptyList<ReferrerOption>()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads the channel catalog with the screen`() = runTest(dispatcher) {
        val viewModel = viewModel(Gateway { channels })
        viewModel.loadScreenData(installationOrderId = null)
        advanceUntilIdle()

        val form = viewModel.uiState.value.registerSubscriptionForm
        assertEquals(ChannelCatalogStatus.READY, form.channelCatalog)
        assertEquals(channels, form.channelOptions)
    }

    @Test
    fun `a Core without the catalog does not ask the channel`() = runTest(dispatcher) {
        val viewModel = viewModel(Gateway { error("404") })
        viewModel.loadScreenData(installationOrderId = null)
        advanceUntilIdle()
        assertEquals(ChannelCatalogStatus.UNAVAILABLE, viewModel.uiState.value.registerSubscriptionForm.channelCatalog)

        assertEquals(ChannelCatalogStatus.UNAVAILABLE, viewModel(null).uiState.value.registerSubscriptionForm.channelCatalog)
    }

    @Test
    fun `choosing a referral and its referrer fills and checks the form`() = runTest(dispatcher) {
        val viewModel = viewModel(Gateway { channels })
        viewModel.loadScreenData(installationOrderId = null)
        advanceUntilIdle()

        viewModel.onIntent(RegisterSubscriptionIntent.AcquisitionChannelSelected("REFERRAL"))
        var form = viewModel.uiState.value.registerSubscriptionForm
        assertEquals("REFERRAL", form.acquisitionChannel)
        assertNull(form.acquisitionChannelError)

        viewModel.onIntent(RegisterSubscriptionIntent.ReferrerSelected(rosa))
        form = viewModel.uiState.value.registerSubscriptionForm
        assertEquals(rosa, form.referrer)
        assertNull(form.referrerError)

        viewModel.onIntent(RegisterSubscriptionIntent.ReferrerCleared)
        form = viewModel.uiState.value.registerSubscriptionForm
        assertNull(form.referrer)
        assertEquals("Elige al cliente que lo refirió", form.referrerError)

        viewModel.onIntent(RegisterSubscriptionIntent.AcquisitionChannelSelected("OTHER"))
        viewModel.onIntent(RegisterSubscriptionIntent.AcquisitionChannelDetailChanged("Feria"))
        form = viewModel.uiState.value.registerSubscriptionForm
        assertEquals("Feria", form.acquisitionChannelDetail)
        assertNull(form.validate(FormFieldKey.ACQUISITION_CHANNEL_DETAIL))
    }

    @Test
    fun `an order with a seller starts on the field seller channel`() = runTest(dispatcher) {
        val orders = mockk<InstallationOrderUseCase>()
        coEvery { orders.getInstallationOrderByIdResult(7) } returns Result.success(
            com.dscorp.ispadmin.domain.model.InstallationOrder(id = 7, customerFirstName = "Ana", seller = User(id = 3, name = "V", lastName = "S"))
        )
        val viewModel = viewModel(Gateway { channels }, orders)
        viewModel.loadScreenData(installationOrderId = 7)
        advanceUntilIdle()

        assertEquals("FIELD_SALES", viewModel.uiState.value.registerSubscriptionForm.acquisitionChannel)
    }

    private fun viewModel(gateway: AcquisitionChannelGateway?, orders: InstallationOrderUseCase = mockk(relaxed = true)): RegisterSubscriptionComposeViewModel {
        val getCatalog = mockk<GetRegistrationCatalogUseCase>()
        coEvery { getCatalog() } returns Result.success(
            RegistrationCatalog(
                plans = listOf(CatalogPlan("p1", "Plan", 10.0, "100", "100", "FIBER")),
                places = emptyList(),
                napBoxes = emptyList(),
                onus = emptyList(),
                coreDevices = listOf(CatalogCoreDevice(id = 10, name = "Core-A", disabled = false)),
            )
        )
        val onus = mockk<GetAvailableOnuListUseCase>()
        coEvery { onus() } returns Result.success(emptyList())
        val session = mockk<GetUserSessionUseCase>()
        coEvery { session() } returns Result.success(User(id = 1, name = "T", lastName = "U"))
        return RegisterSubscriptionComposeViewModel(
            getAvailableOnuListUseCase = onus,
            getRegistrationCatalogUseCase = getCatalog,
            getPlaceFromLocationUseCase = mockk(relaxed = true),
            registerSubscriptionUseCase = mockk(relaxed = true),
            getUserSessionUseCase = session,
            getNearNapBoxesUseCase = mockk(relaxed = true),
            installationOrderUseCase = orders,
            retryTr069ProvisioningUseCase = mockk(relaxed = true),
            pollRegistrationProgressUseCase = mockk(relaxed = true),
            observabilityClient = mockk(relaxed = true),
            mainImmediate = dispatcher,
            subscriptionActionsRepository = actions,
            acquisitionChannels = gateway,
        )
    }
}
