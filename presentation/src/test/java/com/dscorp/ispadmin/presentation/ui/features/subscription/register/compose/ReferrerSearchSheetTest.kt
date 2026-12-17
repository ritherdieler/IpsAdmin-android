package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dscorp.ispadmin.R
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp")
class ReferrerSearchSheetTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val rosa = ReferrerOption(40, "Rosa Quispe Huamán", "DNI ···3388 · La Villa · Activa")
    private var picked: ReferrerOption? = null
    private var retried = 0

    private fun show(state: ReferrerSearchUiState) {
        composeRule.activity.setTheme(R.style.Theme_IspAdminAndroid)
        composeRule.setContent {
            MaterialTheme {
                ReferrerSearchSheet(
                    state = state,
                    onQueryChanged = {},
                    onRetry = { retried++ },
                    onSelect = { picked = it },
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun `asks for 3 letters before searching`() {
        show(ReferrerSearchUiState())
        composeRule.onNodeWithText("¿Quién lo refirió?").assertExists()
        composeRule.onNodeWithText("Escribe al menos 3 letras del nombre, el DNI o el teléfono.").assertExists()
    }

    @Test
    fun `picks a customer from the results`() {
        show(ReferrerSearchUiState("quis", ReferrerSearchState.Results(listOf(rosa))))
        composeRule.onNodeWithText("DNI ···3388 · La Villa · Activa").assertExists()
        composeRule.onNodeWithText("Rosa Quispe Huamán").performClick()
        assertEquals(rosa, picked)
    }

    @Test
    fun `says nobody matched and points to Otro`() {
        show(ReferrerSearchUiState("xyz", ReferrerSearchState.Empty))
        composeRule.onNodeWithText("No hay clientes con «xyz».").assertExists()
        composeRule.onNodeWithText("¿No es cliente? Vuelve y elige Otro, y escribe quién lo recomendó.").assertExists()
    }

    @Test
    fun `a failed search offers a retry`() {
        show(ReferrerSearchUiState("quis", ReferrerSearchState.Error))
        composeRule.onNodeWithText("No se pudo buscar. Revisa tu conexión.").assertExists()
        composeRule.onNodeWithText("Reintentar").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun `shows that it is searching`() {
        show(ReferrerSearchUiState("quis", ReferrerSearchState.Loading))
        composeRule.onNodeWithText("Buscando…").assertExists()
    }
}
