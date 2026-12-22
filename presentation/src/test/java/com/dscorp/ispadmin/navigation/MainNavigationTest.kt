package com.dscorp.ispadmin.navigation

import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Installation
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Outlay
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Payment
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Plan
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Subscription
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.SupportTicket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainNavigationTest {

    @Test
    fun `bottom bar follows the role`() {
        assertEquals(
            listOf(MainDestination.HOME, MainDestination.SUBSCRIPTIONS, MainDestination.TICKETS, MainDestination.CASH, MainDestination.MORE),
            MainNavigation.bottomBarFor(UserType.ADMIN),
        )
        assertEquals(
            listOf(MainDestination.HOME, MainDestination.SUBSCRIPTIONS, MainDestination.CASH, MainDestination.MORE),
            MainNavigation.bottomBarFor(UserType.ACCOUNTANT),
        )
        assertEquals(
            listOf(MainDestination.HOME, MainDestination.SUBSCRIPTIONS, MainDestination.CASH, MainDestination.TICKETS, MainDestination.MORE),
            MainNavigation.bottomBarFor(UserType.SECRETARY),
        )
        assertEquals(
            listOf(MainDestination.TODAY, MainDestination.TICKETS, MainDestination.INSTALLATIONS, MainDestination.SUBSCRIPTIONS, MainDestination.MORE),
            MainNavigation.bottomBarFor(UserType.TECHNICIAN),
        )
        assertEquals(listOf(MainDestination.INSTALLATIONS, MainDestination.SUBSCRIPTIONS, MainDestination.MORE), MainNavigation.bottomBarFor(UserType.SALES))
    }

    @Test
    fun technicianTabsIncludeOrdersWhenEnabled() {
        assertEquals(
            listOf(MainDestination.TODAY, MainDestination.TICKETS, MainDestination.INSTALLATIONS, MainDestination.ORDERS, MainDestination.MORE),
            MainNavigation.bottomBarFor(UserType.TECHNICIAN, inventoryEnabled = true),
        )
        assertEquals("Pedidos", MainDestination.ORDERS.label)
        val chrome = MainNavigation.shellChrome(UserType.TECHNICIAN, FeatureRoutes.Inventory.Issues, inventoryEnabled = true)
        assertEquals(MainDestination.ORDERS, chrome.selected)
        assertFalse(chrome.showBack)
        assertFalse(chrome.showTopBar)
        assertTrue(MainNavigation.shellChrome(UserType.TECHNICIAN, FeatureRoutes.Inventory.IssueDetail(4), inventoryEnabled = true).showBack)
    }

    @Test
    fun ordersHiddenWhenDisabled() {
        assertEquals(MainNavigation.bottomBarFor(UserType.TECHNICIAN), MainNavigation.bottomBarFor(UserType.TECHNICIAN, inventoryEnabled = false))
        UserType.entries.forEach { type ->
            assertFalse(type.name, MainDestination.ORDERS in MainNavigation.bottomBarFor(type, inventoryEnabled = false))
            if (type != UserType.TECHNICIAN) {
                assertEquals(type.name, MainNavigation.bottomBarFor(type), MainNavigation.bottomBarFor(type, inventoryEnabled = true))
                assertEquals(type.name, MainNavigation.moreItemsFor(type), MainNavigation.moreItemsFor(type, inventoryEnabled = true))
            }
        }
        assertFalse(MoreItem.SUBSCRIPTIONS in MainNavigation.moreItemsFor(UserType.TECHNICIAN))
    }

    @Test
    fun subscriptionsStayReachableForTechniciansWithOrdersTab() {
        val reachable = MainNavigation.bottomBarFor(UserType.TECHNICIAN, inventoryEnabled = true).map { it.route } +
            MainNavigation.moreItemsFor(UserType.TECHNICIAN, inventoryEnabled = true).map { it.route }
        assertTrue(Subscription.Find in reachable)
        assertTrue(Installation.List in reachable)
        assertTrue(SupportTicket.List in reachable)
        assertEquals(Subscription.Find, MainNavigation.moreItemsFor(UserType.TECHNICIAN, pendingCount = 0, inventoryEnabled = true).first { it.label == "Suscripciones" }.route)
    }

    @Test
    fun inventoryRoutesResolve() {
        assertEquals(FeatureRoutes.Inventory.Issues, FeatureRoutes.FromString(FeatureRoutes.Inventory.Issues::class.qualifiedName))
        assertEquals(
            FeatureRoutes.Inventory.IssueDetail(0),
            FeatureRoutes.FromString("${FeatureRoutes.Inventory.IssueDetail::class.qualifiedName}/{issueId}"),
        )
        assertEquals(
            FeatureRoutes.Inventory.NewIssue(0),
            FeatureRoutes.FromString("${FeatureRoutes.Inventory.NewIssue::class.qualifiedName}/{orderId}"),
        )
    }

    @Test
    fun `roles without operations only get more and start there`() {
        listOf(UserType.LOGISTIC, UserType.CLIENT).forEach { type ->
            assertEquals(type.name, listOf(MainDestination.MORE), MainNavigation.bottomBarFor(type))
            assertEquals(type.name, listOf(MoreItem.PROFILE), MainNavigation.moreItemsFor(type))
            assertEquals(type.name, FeatureRoutes.More, MainNavigation.startRouteFor(type))
        }
    }

    // Migrated from DrawerNavigationRolesTest: no role may crash the shell.
    @Test
    fun `every user type gets navigation without crashing`() {
        UserType.entries.forEach { type ->
            assertTrue("$type has no bar", MainNavigation.bottomBarFor(type).isNotEmpty())
            assertTrue("$type has no profile", MoreItem.PROFILE in MainNavigation.moreItemsFor(type))
        }
    }

    // Migrated from DrawerNavigationPendingSubscriptionsTest.
    @Test
    fun `technician reaches pending subscriptions and registration`() {
        val items = MainNavigation.moreItemsFor(UserType.TECHNICIAN, pendingCount = 1)
        assertEquals(Subscription.PendingSubscriptions, items.first { it.label == "Pendientes de envío" }.route)
        assertTrue(items.any { it.route == Subscription.Register() })
    }

    @Test
    fun `pending subscriptions entry is hidden with zero pending`() {
        UserType.entries.forEach { type ->
            assertFalse(type.name, MoreItem.PENDING_SUBSCRIPTIONS in MainNavigation.moreItemsFor(type, pendingCount = 0))
        }
        // The rest of the role's entries are untouched.
        assertEquals(
            MainNavigation.moreItemsFor(UserType.TECHNICIAN) - MoreItem.PENDING_SUBSCRIPTIONS,
            MainNavigation.moreItemsFor(UserType.TECHNICIAN, pendingCount = 0),
        )
    }

    @Test
    fun `pending subscriptions entry is shown with its count when there are pending`() {
        listOf(UserType.ADMIN, UserType.ACCOUNTANT, UserType.SECRETARY, UserType.TECHNICIAN).forEach { type ->
            assertTrue(type.name, MoreItem.PENDING_SUBSCRIPTIONS in MainNavigation.moreItemsFor(type, pendingCount = 2))
        }
        assertEquals(MainNavigation.moreItemsFor(UserType.TECHNICIAN), MainNavigation.moreItemsFor(UserType.TECHNICIAN, pendingCount = 2))
    }

    @Test
    fun `start route is the first bar destination`() {
        assertEquals(FeatureRoutes.Dashboard, MainNavigation.startRouteFor(UserType.SECRETARY))
        assertEquals(FeatureRoutes.Dashboard, MainNavigation.startRouteFor(UserType.TECHNICIAN))
        assertEquals(Installation.List, MainNavigation.startRouteFor(UserType.SALES))
    }

    @Test
    fun `every destination of the old drawer stays reachable for each role`() {
        val oldDrawer: Map<UserType, Set<Any>> = mapOf(
            UserType.ADMIN to setOf(
                FeatureRoutes.Dashboard, Subscription.Find, Subscription.Register(), Subscription.PendingSubscriptions,
                SupportTicket.List, SupportTicket.Create, Installation.List, Payment.FindPayer, Outlay.Register,
                FeatureRoutes.Profile, Plan.List,
            ),
            UserType.ACCOUNTANT to setOf(
                FeatureRoutes.Dashboard, Subscription.Find, Subscription.Register(), Subscription.PendingSubscriptions,
                SupportTicket.List, SupportTicket.Create, Installation.List, Payment.FindPayer, Outlay.Register,
                FeatureRoutes.Profile,
            ),
            UserType.SECRETARY to setOf(
                FeatureRoutes.Dashboard, Subscription.Find, Subscription.PendingSubscriptions, SupportTicket.List,
                SupportTicket.Create, Installation.List, Payment.FindPayer, Outlay.Register, FeatureRoutes.Profile,
            ),
            UserType.TECHNICIAN to setOf(
                SupportTicket.List, Installation.List, Subscription.Find, Subscription.Register(),
                Subscription.PendingSubscriptions, FeatureRoutes.Profile,
            ),
            UserType.SALES to setOf(Installation.List, FeatureRoutes.Profile),
        )
        oldDrawer.forEach { (type, routes) ->
            val reachable = MainNavigation.bottomBarFor(type).map { it.route } + MainNavigation.moreItemsFor(type).map { it.route }
            assertEquals(type.name, emptySet<Any>(), routes - reachable.toSet())
        }
    }

    @Test
    fun `only registrar roles see register subscription in more`() {
        assertTrue(MoreItem.REGISTER_SUBSCRIPTION in MainNavigation.moreItemsFor(UserType.TECHNICIAN))
        assertFalse(MoreItem.REGISTER_SUBSCRIPTION in MainNavigation.moreItemsFor(UserType.SECRETARY))
        assertTrue(MoreItem.PLANS in MainNavigation.moreItemsFor(UserType.ADMIN))
        assertFalse(MoreItem.PLANS in MainNavigation.moreItemsFor(UserType.ACCOUNTANT))
    }

    @Test
    fun `top level screens show the bar and no back arrow`() {
        val chrome = MainNavigation.shellChrome(UserType.SECRETARY, Subscription.Find)
        assertFalse(chrome.showBack)
        assertEquals(MainNavigation.bottomBarFor(UserType.SECRETARY), chrome.bottomBar)
        assertEquals(MainDestination.SUBSCRIPTIONS, chrome.selected)
        assertEquals("Suscripciones", chrome.title)
    }

    @Test
    fun `secondary screens show a back arrow and hide the bar`() {
        val chrome = MainNavigation.shellChrome(UserType.SECRETARY, Subscription.Details(0))
        assertTrue(chrome.showBack)
        assertEquals(emptyList<MainDestination>(), chrome.bottomBar)
        assertEquals("Ficha de suscripción", chrome.title)
    }

    @Test
    fun `a destination outside the role bar is secondary`() {
        val chrome = MainNavigation.shellChrome(UserType.ACCOUNTANT, SupportTicket.List)
        assertTrue(chrome.showBack)
        assertEquals(emptyList<MainDestination>(), chrome.bottomBar)
    }

    @Test
    fun `dashboard keeps the bar but draws its own top bar`() {
        val chrome = MainNavigation.shellChrome(UserType.ADMIN, FeatureRoutes.Dashboard)
        assertFalse(chrome.showTopBar)
        assertEquals(MainDestination.HOME, chrome.selected)
    }

    @Test
    fun `a single destination role hides the bar`() {
        assertEquals(emptyList<MainDestination>(), MainNavigation.shellChrome(UserType.LOGISTIC, FeatureRoutes.More).bottomBar)
    }

    @Test
    fun `screens that showed ISP Admin get their own title`() {
        assertEquals("Planes", MainNavigation.screenTitle(Plan.List))
        assertEquals("Registro de la ONU", MainNavigation.screenTitle(Subscription.Provisioning(0)))
        assertEquals("Más", MainNavigation.screenTitle(FeatureRoutes.More))
    }

    @Test
    fun `route names resolve plans and more`() {
        assertEquals(Plan.List, FeatureRoutes.FromString(Plan.List::class.qualifiedName))
        assertEquals(FeatureRoutes.More, FeatureRoutes.FromString(FeatureRoutes.More::class.qualifiedName))
    }

    @Test
    fun `routes with path arguments resolve so secondary screens get title and back`() {
        val details = FeatureRoutes.FromString("${Subscription.Details::class.qualifiedName}/{subscriptionId}")
        assertEquals(Subscription.Details(0), details)
        val chrome = MainNavigation.shellChrome(UserType.ADMIN, details)
        assertTrue(chrome.showBack)
        assertEquals("Ficha de suscripción", chrome.title)
        // The ficha draws its own navy header with the back arrow (a-sus-04).
        assertFalse(chrome.showTopBar)

        assertEquals(
            Payment.History(0, ""),
            FeatureRoutes.FromString("${Payment.History::class.qualifiedName}/{subscriptionId}/{status}"),
        )
        assertEquals(
            Subscription.ChangePlan(0),
            FeatureRoutes.FromString("${Subscription.ChangePlan::class.qualifiedName}/{subscriptionId}"),
        )
        assertEquals(
            SupportTicket.Detail(0),
            FeatureRoutes.FromString("${SupportTicket.Detail::class.qualifiedName}/{ticketId}"),
        )
    }

    @Test
    fun `the subscription search draws its own header like the design`() {
        val chrome = MainNavigation.shellChrome(UserType.ADMIN, Subscription.Find)
        assertFalse(chrome.showTopBar)
        assertEquals(MainDestination.SUBSCRIPTIONS, chrome.selected)
    }

    @Test
    fun `ticket detail and close draw their own top bar`() {
        assertFalse(MainNavigation.shellChrome(UserType.TECHNICIAN, SupportTicket.Detail(3609)).showTopBar)
        assertFalse(MainNavigation.shellChrome(UserType.TECHNICIAN, SupportTicket.Close(3609)).showTopBar)
        assertFalse(MainNavigation.shellChrome(UserType.SECRETARY, SupportTicket.Create).showTopBar)
        assertTrue(MainNavigation.shellChrome(UserType.TECHNICIAN, SupportTicket.Detail(3609)).showBack)
    }

    @Test
    fun `technicians start on today and sales draw their own agenda header`() {
        val today = MainNavigation.shellChrome(UserType.TECHNICIAN, FeatureRoutes.Dashboard)
        assertEquals("Hoy", today.title)
        assertEquals(MainDestination.TODAY, today.selected)
        assertFalse(today.showTopBar)
        assertFalse(MainNavigation.shellChrome(UserType.SALES, Installation.List).showTopBar)
        assertTrue(MainNavigation.shellChrome(UserType.ADMIN, Installation.List).showTopBar)
        assertFalse(MainNavigation.shellChrome(UserType.TECHNICIAN, Subscription.Register()).showTopBar)
    }

    @Test
    fun `caja draws its own header and searching payments is a secondary screen`() {
        assertFalse(MainNavigation.shellChrome(UserType.SECRETARY, Payment.FindPayer).showTopBar)
        val search = MainNavigation.shellChrome(UserType.SECRETARY, Payment.SearchPayers)
        assertEquals("Buscar pagos", search.title)
        assertTrue(search.showBack)
        // Search and payment detail draw their own header with back, as in a-caj-05/06.
        assertFalse(search.showTopBar)
        assertFalse(MainNavigation.shellChrome(UserType.SECRETARY, Payment.Receipt(46790)).showTopBar)
        assertTrue(MainNavigation.shellChrome(UserType.SECRETARY, Payment.Receipt(46790)).bottomBar.isEmpty())
    }

    @Test
    fun `collection roles find the month outlays in more`() {
        listOf(UserType.ADMIN, UserType.ACCOUNTANT, UserType.SECRETARY).forEach { type ->
            assertTrue(type.name, MoreItem.OUTLAYS in MainNavigation.moreItemsFor(type))
        }
        assertEquals("Egresos", MainNavigation.shellChrome(UserType.ADMIN, Outlay.Month).title)
    }

    @Test
    fun `reports are for admins and accountants`() {
        assertTrue(MoreItem.REPORTS in MainNavigation.moreItemsFor(UserType.ADMIN))
        assertTrue(MoreItem.REPORTS in MainNavigation.moreItemsFor(UserType.ACCOUNTANT))
        assertFalse(MoreItem.REPORTS in MainNavigation.moreItemsFor(UserType.SECRETARY))
        assertEquals("Reportes", MainNavigation.shellChrome(UserType.ADMIN, com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Reports).title)
    }

    @Test
    fun `the network map is for admins and technicians`() {
        assertTrue(MoreItem.NETWORK_MAP in MainNavigation.moreItemsFor(UserType.ADMIN))
        assertTrue(MoreItem.NETWORK_MAP in MainNavigation.moreItemsFor(UserType.TECHNICIAN))
        assertFalse(MoreItem.NETWORK_MAP in MainNavigation.moreItemsFor(UserType.SALES))
        assertEquals("Caja NAP", MainNavigation.shellChrome(UserType.ADMIN, com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.NapDetail(13)).title)
    }

    @Test
    fun `OLT tools are only for admins`() {
        assertTrue(MoreItem.OLT_TOOLS in MainNavigation.moreItemsFor(UserType.ADMIN))
        UserType.entries.filter { it != UserType.ADMIN }.forEach { assertFalse(it.name, MoreItem.OLT_TOOLS in MainNavigation.moreItemsFor(it)) }
    }

    private val inventoryRoutes: List<FeatureRoutes> =
        FeatureRoutes.Inventory::class.sealedSubclasses.map { FeatureRoutes.FromString(it.qualifiedName) }

    @Test
    fun everyInventoryRouteDrawsItsOwnTopBar() {
        assertTrue(inventoryRoutes.none { it is FeatureRoutes.Home })
        assertEquals(7, inventoryRoutes.size)
        UserType.entries.forEach { type ->
            inventoryRoutes.forEach { route ->
                assertFalse("$type $route", MainNavigation.shellChrome(type, route, inventoryEnabled = true).showTopBar)
            }
        }
        assertEquals("Rendir salida", MainNavigation.screenTitle(FeatureRoutes.Inventory.IssueReport(1)))
    }

    @Test
    fun leavingOrdersWhenTheModuleTurnsOff() {
        val start = MainNavigation.startRouteFor(UserType.TECHNICIAN)
        assertEquals(start, MainNavigation.redirectWhenModuleOff(UserType.TECHNICIAN, FeatureRoutes.Inventory.Issues, inventoryEnabled = false, capabilitiesResolved = true))
        assertEquals(null, MainNavigation.redirectWhenModuleOff(UserType.TECHNICIAN, FeatureRoutes.Inventory.Issues, inventoryEnabled = false, capabilitiesResolved = false))
        assertEquals(null, MainNavigation.redirectWhenModuleOff(UserType.TECHNICIAN, FeatureRoutes.Inventory.Issues, inventoryEnabled = true, capabilitiesResolved = true))
        assertEquals(null, MainNavigation.redirectWhenModuleOff(UserType.TECHNICIAN, FeatureRoutes.Dashboard, inventoryEnabled = false, capabilitiesResolved = true))
        assertEquals(MainDestination.TODAY, MainNavigation.shellChrome(UserType.TECHNICIAN, start).selected)
    }

    @Test
    fun subscriptionsHasBackOnlyWhenItIsNotATab() {
        assertTrue(MainNavigation.shellChrome(UserType.TECHNICIAN, Subscription.Find, inventoryEnabled = true).showBack)
        assertFalse(MainNavigation.shellChrome(UserType.TECHNICIAN, Subscription.Find, inventoryEnabled = false).showBack)
        listOf(UserType.ADMIN, UserType.ACCOUNTANT, UserType.SECRETARY, UserType.SALES).forEach { type ->
            assertFalse(type.name, MainNavigation.shellChrome(type, Subscription.Find, inventoryEnabled = true).showBack)
        }
    }
}
