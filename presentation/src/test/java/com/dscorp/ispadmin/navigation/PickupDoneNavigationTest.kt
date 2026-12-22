package com.dscorp.ispadmin.navigation

import android.app.Application
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.createGraph
import androidx.navigation.compose.composable
import androidx.test.core.app.ApplicationProvider
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PickupDoneNavigationTest {
    private fun controller(): NavHostController = NavHostController(ApplicationProvider.getApplicationContext()).apply {
        navigatorProvider.addNavigator(ComposeNavigator())
        graph = createGraph(startDestination = FeatureRoutes.Dashboard) {
            composable<FeatureRoutes.Dashboard> {}
            composable<FeatureRoutes.SupportTicket.List> {}
            composable<FeatureRoutes.SupportTicket.Detail> {}
            composable<FeatureRoutes.Inventory.Pickups> {}
            composable<FeatureRoutes.Inventory.FieldPickup> {}
        }
    }

    private fun NavHostController.routes() = currentBackStack.value.mapNotNull { it.destination.route?.substringBefore('/')?.substringBefore('?') }

    @Test
    fun finishingAPickupFromANotificationLeavesACleanStack() {
        val nav = controller()
        nav.navigate(FeatureRoutes.Inventory.Pickups())
        nav.navigate(FeatureRoutes.SupportTicket.Detail(7))
        nav.navigate(FeatureRoutes.Inventory.FieldPickup(7))

        nav.navigateToRoot(FeatureRoutes.SupportTicket.List)

        assertEquals(listOf(FeatureRoutes.Dashboard::class.qualifiedName, FeatureRoutes.SupportTicket.List::class.qualifiedName), nav.routes())
    }
}
