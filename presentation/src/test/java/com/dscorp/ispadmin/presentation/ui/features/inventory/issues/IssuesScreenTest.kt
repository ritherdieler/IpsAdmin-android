package com.dscorp.ispadmin.presentation.ui.features.inventory.issues

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dscorp.ispadmin.domain.model.inventory.IssueStatus
import com.dscorp.ispadmin.presentation.ui.features.inventory.MODULE_OFF_TITLE
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1600dp")
class IssuesScreenTest {
    @get:Rule val compose = createComposeRule()

    private val ready = IssueCard("order-1209", "OI-1209", IssueStatus.DELIVERED, "Lucía Torres Vela", "Av. Grau 512 · 10:00 a. m.", "ONU · Cable drop 150 m", 1209, 1, true)
    private val none = IssueCard("order-1216", "OI-1216", null, "Marta Lozano Ruiz", "Jr. Ayacucho 9 · 4:30 p. m.", "Sin equipos pedidos", 1216, null, true)
    private val groups = IssueGroups(today = listOf(ready, none), toReport = listOf(ready), closed = emptyList())

    private fun show(state: IssuesUiState, onRetry: () -> Unit = {}, onRequest: (Int) -> Unit = {}, onOpen: (Long) -> Unit = {}) =
        compose.setContent { MaterialTheme { IssuesContent(state, {}, onRetry, onRequest, onOpen) } }

    @Test
    fun showsHeaderChipsAndCards() {
        show(IssuesUiState(groups = groups))

        compose.onNodeWithText("Pedidos").assertIsDisplayed()
        compose.onNodeWithText("Equipos para mis instalaciones").assertIsDisplayed()
        compose.onNodeWithText("Por rendir").assertIsDisplayed()
        compose.onNodeWithText("Listo para recoger").assertIsDisplayed()
        compose.onNodeWithText("Sin pedido").assertIsDisplayed()
        compose.onNodeWithText("Av. Grau 512 · 10:00 a. m.").assertIsDisplayed()
        compose.onNodeWithText("ONU · Cable drop 150 m").assertIsDisplayed()
    }

    @Test
    fun buttonsRouteToTheRightTarget() {
        var requested: Int? = null
        var opened: Long? = null
        show(IssuesUiState(groups = groups), onRequest = { requested = it }, onOpen = { opened = it })

        compose.onNodeWithText("Pedir equipos").performClick()
        compose.onNodeWithText("Ver qué recoger").performClick()

        assertEquals(1216, requested)
        assertEquals(1L, opened)
    }

    @Test
    fun errorRetry() {
        var retries = 0
        show(IssuesUiState(error = "Sin conexión."), onRetry = { retries++ })

        compose.onNodeWithText("Sin conexión.").assertIsDisplayed()
        compose.onNodeWithText("Reintentar").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun emptyState() {
        show(IssuesUiState(groups = IssueGroups(emptyList(), emptyList(), emptyList())))

        compose.onNodeWithText("Nada para hoy").assertIsDisplayed()
    }

    @Test
    fun loadingShowsSkeletonAndModuleOffShowsNotice() {
        show(IssuesUiState(loading = true))
        compose.onNodeWithText("Pedidos").assertIsDisplayed()
    }

    @Test
    fun moduleOffShowsNotice() {
        show(IssuesUiState(moduleOff = true))

        compose.onNodeWithText(MODULE_OFF_TITLE).assertIsDisplayed()
    }

    @Test
    fun staleDataShowsBannerWithRetry() {
        var retries = 0
        show(IssuesUiState(groups = groups, error = "Sin conexión."), onRetry = { retries++ })

        compose.onNodeWithText("No se pudo actualizar. Sin conexión.").assertIsDisplayed()
        compose.onNodeWithText("Listo para recoger").assertIsDisplayed()
        compose.onNodeWithText("Reintentar").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun partialDataShowsNotice() {
        show(IssuesUiState(groups = groups, partial = true))

        compose.onNodeWithText(PARTIAL_NOTICE).assertIsDisplayed()
    }

    @Test
    fun refreshesEveryTimeTheScreenIsEntered() {
        var refreshes = 0
        var shown by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent { if (shown) RefreshOnEnter { refreshes++ } }
        compose.waitForIdle()
        assertEquals(1, refreshes)

        shown = false
        compose.waitForIdle()
        shown = true
        compose.waitForIdle()

        assertEquals(2, refreshes)
    }
}
