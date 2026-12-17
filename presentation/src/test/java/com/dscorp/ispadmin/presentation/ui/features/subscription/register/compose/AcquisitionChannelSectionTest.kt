package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.dscorp.ispadmin.R
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelCatalogStatus
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelOption
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionFormState
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionIntent
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionState
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionWizardStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h2400dp")
class AcquisitionChannelSectionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val intents = mutableListOf<RegisterSubscriptionIntent>()
    private val rosa = ReferrerOption(40, "Rosa Quispe Huamán", "DNI ···3388 · La Villa · Activa")
    private val catalog = listOf(
        ChannelOption("FIELD_SELLER", "Vendedor en campo"),
        ChannelOption("REFERRAL", "Referido por un cliente"),
        ChannelOption("PHONE_CALL", "Llamada directa"),
        ChannelOption("OTHER", "Otro"),
    )

    private fun show(form: RegisterSubscriptionFormState, step: RegisterSubscriptionWizardStep = RegisterSubscriptionWizardStep.CLIENT_LOCATION) {
        composeRule.activity.setTheme(R.style.Theme_IspAdminAndroid)
        composeRule.setContent {
            MaterialTheme {
                RegisterSubscriptionForm(
                    formState = RegisterSubscriptionState(registerSubscriptionForm = form, wizardStep = step),
                    onIntent = { intents += it },
                    referrerSearch = { _, _ -> Text("hoja de búsqueda") },
                )
            }
        }
    }

    private fun ready(channel: String? = null) = RegisterSubscriptionFormState(
        channelCatalog = ChannelCatalogStatus.READY,
        channelOptions = catalog,
        acquisitionChannel = channel,
    )

    @Test
    fun `the client step asks how the customer arrived`() {
        show(ready())
        composeRule.onNodeWithText("¿Cómo llegó el cliente? *").performScrollTo()
        composeRule.onNodeWithText("Llamada directa").performScrollTo().performClick()
        assertEquals(RegisterSubscriptionIntent.AcquisitionChannelSelected("PHONE_CALL"), intents.last())
    }

    @Test
    fun `an old Core leaves the question out`() {
        show(RegisterSubscriptionFormState())
        composeRule.onAllNodesWithText("¿Cómo llegó el cliente? *").assertCountEquals(0)
    }

    @Test
    fun `a referral without referrer opens the search`() {
        show(ready("REFERRAL"))
        composeRule.onNodeWithText("Buscar cliente que lo refirió").performScrollTo().performClick()
        composeRule.onNodeWithText("hoja de búsqueda").assertExists()
    }

    @Test
    fun `a chosen referrer shows with a change button`() {
        show(ready("REFERRAL").copy(referrer = rosa))
        composeRule.onNodeWithText("Rosa Quispe Huamán").performScrollTo()
        composeRule.onNodeWithText("DNI ···3388 · La Villa · Activa").assertExists()
        composeRule.onNodeWithText("Cambiar").performScrollTo().performClick()
        composeRule.onNodeWithText("hoja de búsqueda").assertExists()
    }

    @Test
    fun `other asks which channel`() {
        show(ready("OTHER"))
        composeRule.onNodeWithText("¿Cuál? *").performScrollTo()
    }

    @Test
    fun `the review shows the channel and who referred`() {
        show(ready("REFERRAL").copy(referrer = rosa), RegisterSubscriptionWizardStep.CONFIRMATION)
        composeRule.onNodeWithText("Cómo llegó").performScrollTo()
        composeRule.onNodeWithText("Referido por un cliente").assertExists()
        composeRule.onNodeWithText("Lo refirió Rosa Quispe Huamán").assertExists()
    }
}
