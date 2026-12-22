package com.dscorp.ispadmin.navigation

import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Installation
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Payment
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.Subscription
import com.dscorp.ispadmin.navigation.NavRoutes.FeatureRoutes.SupportTicket

/** Root destinations shown in the bottom bar. Caja opens the payer finder until the cash screen exists. */
enum class MainDestination(val label: String, val route: FeatureRoutes) {
    HOME("Inicio", FeatureRoutes.Dashboard),
    TODAY("Hoy", FeatureRoutes.Dashboard),
    SUBSCRIPTIONS("Suscripciones", Subscription.Find),
    TICKETS("Tickets", SupportTicket.List),
    CASH("Caja", Payment.FindPayer),
    INSTALLATIONS("Instalaciones", Installation.List),
    ORDERS("Pedidos", FeatureRoutes.Inventory.Issues),
    MORE("Más", FeatureRoutes.More),
}

/** Secondary entries listed in «Más», filtered by role. */
enum class MoreItem(val label: String, val route: FeatureRoutes) {
    /** Reachable from «Más» only for technicians while the warehouse bar replaces its Suscripciones tab. */
    SUBSCRIPTIONS("Suscripciones", Subscription.Find),
    /** Only for technicians while the warehouse is on. */
    PICKUPS("Recojos", FeatureRoutes.Inventory.Pickups()),
    REGISTER_SUBSCRIPTION("Registrar suscripción", Subscription.Register()),
    CREATE_TICKET("Nuevo ticket", SupportTicket.Create),
    SUPPORT_TICKETS("Tickets de soporte", SupportTicket.List),
    INSTALLATION_ORDERS("Órdenes de instalación", Installation.List),
    PENDING_SUBSCRIPTIONS("Pendientes de envío", Subscription.PendingSubscriptions),
    OUTLAYS("Egresos", FeatureRoutes.Outlay.Month),
    REGISTER_OUTLAY("Registrar egreso", FeatureRoutes.Outlay.Register),
    PLANS("Planes", FeatureRoutes.Plan.List),
    REPORTS("Reportes", FeatureRoutes.Reports),
    NETWORK_MAP("Mapa de red", FeatureRoutes.NetworkMap),
    OLT_TOOLS("Herramientas OLT", FeatureRoutes.OltTools),
    PROFILE("Mi perfil", FeatureRoutes.Profile),
}

data class ShellChrome(
    val title: String,
    val showBack: Boolean,
    val showTopBar: Boolean,
    val bottomBar: List<MainDestination>,
    val selected: MainDestination?,
)

object MainNavigation {
    private const val DEFAULT_TITLE = "IspAdmin"

    /** [inventoryEnabled] adds «Pedidos» for technicians (replacing Suscripciones, which moves to «Más»); other roles are unchanged. */
    fun bottomBarFor(type: UserType, inventoryEnabled: Boolean = false): List<MainDestination> = when (type) {
        UserType.ADMIN -> listOf(MainDestination.HOME, MainDestination.SUBSCRIPTIONS, MainDestination.TICKETS, MainDestination.CASH, MainDestination.MORE)
        UserType.ACCOUNTANT -> listOf(MainDestination.HOME, MainDestination.SUBSCRIPTIONS, MainDestination.CASH, MainDestination.MORE)
        UserType.SECRETARY -> listOf(MainDestination.HOME, MainDestination.SUBSCRIPTIONS, MainDestination.CASH, MainDestination.TICKETS, MainDestination.MORE)
        UserType.TECHNICIAN ->
            if (inventoryEnabled) listOf(MainDestination.TODAY, MainDestination.TICKETS, MainDestination.INSTALLATIONS, MainDestination.ORDERS, MainDestination.MORE)
            else listOf(MainDestination.TODAY, MainDestination.TICKETS, MainDestination.INSTALLATIONS, MainDestination.SUBSCRIPTIONS, MainDestination.MORE)
        UserType.SALES -> listOf(MainDestination.INSTALLATIONS, MainDestination.SUBSCRIPTIONS, MainDestination.MORE)
        UserType.LOGISTIC, UserType.CLIENT -> listOf(MainDestination.MORE)
    }

    /** The role's entries; «Pendientes de envío» only while the offline queue still holds registrations. */
    fun moreItemsFor(type: UserType, pendingCount: Int, inventoryEnabled: Boolean = false): List<MoreItem> =
        moreItemsFor(type, inventoryEnabled).filter { it != MoreItem.PENDING_SUBSCRIPTIONS || pendingCount > 0 }

    fun moreItemsFor(type: UserType, inventoryEnabled: Boolean = false): List<MoreItem> = when (type) {
        UserType.ADMIN -> listOf(
            MoreItem.REGISTER_SUBSCRIPTION, MoreItem.CREATE_TICKET, MoreItem.INSTALLATION_ORDERS,
            MoreItem.PENDING_SUBSCRIPTIONS, MoreItem.OUTLAYS, MoreItem.REGISTER_OUTLAY, MoreItem.PLANS, MoreItem.REPORTS, MoreItem.NETWORK_MAP, MoreItem.OLT_TOOLS, MoreItem.PROFILE,
        )
        UserType.ACCOUNTANT -> listOf(
            MoreItem.REGISTER_SUBSCRIPTION, MoreItem.SUPPORT_TICKETS, MoreItem.CREATE_TICKET, MoreItem.INSTALLATION_ORDERS,
            MoreItem.PENDING_SUBSCRIPTIONS, MoreItem.OUTLAYS, MoreItem.REGISTER_OUTLAY, MoreItem.REPORTS, MoreItem.PROFILE,
        )
        UserType.SECRETARY -> listOf(
            MoreItem.CREATE_TICKET, MoreItem.INSTALLATION_ORDERS, MoreItem.PENDING_SUBSCRIPTIONS,
            MoreItem.OUTLAYS, MoreItem.REGISTER_OUTLAY, MoreItem.PROFILE,
        )
        UserType.TECHNICIAN ->
            (if (inventoryEnabled) listOf(MoreItem.SUBSCRIPTIONS, MoreItem.PICKUPS) else emptyList()) +
                listOf(MoreItem.REGISTER_SUBSCRIPTION, MoreItem.PENDING_SUBSCRIPTIONS, MoreItem.NETWORK_MAP, MoreItem.PROFILE)
        UserType.SALES, UserType.LOGISTIC, UserType.CLIENT -> listOf(MoreItem.PROFILE)
    }

    fun startRouteFor(type: UserType): FeatureRoutes = bottomBarFor(type).first().route

    fun screenTitle(route: FeatureRoutes): String = when (route) {
        is FeatureRoutes.Dashboard -> "Inicio"
        is FeatureRoutes.More -> "Más"
        is FeatureRoutes.Profile -> "Perfil"
        is Subscription.Find -> "Suscripciones"
        is Subscription.Register -> "Nueva suscripción"
        is Subscription.PendingSubscriptions -> "Pendientes de envío"
        is Subscription.Details -> "Ficha de suscripción"
        is Subscription.Provisioning -> "Registro de la ONU"
        is Subscription.ChangePlan -> "Cambiar plan"
        is Subscription.ChangeNap -> "Cambiar caja NAP"
        is Subscription.UpdateLocation -> "Actualizar ubicación"
        is Subscription.DeferCut -> "Postergar corte"
        is Subscription.EditHolder -> "Editar titular"
        is Subscription.Migrate -> "Migrar a fibra óptica"
        is Subscription.Edit -> "Editar suscripción"
        is Payment.Register -> "Registrar pago"
        is Payment.History -> "Historial de pagos"
        is Payment.Detail -> "Detalle de pago"
        is Payment.FindPayer -> "Caja"
        is Payment.SearchPayers -> "Buscar pagos"
        is Payment.Receipt -> "Detalle de pago"
        is SupportTicket.List -> "Tickets"
        is SupportTicket.Create -> "Nuevo ticket"
        is SupportTicket.Detail -> "Ticket"
        is SupportTicket.Close -> "Cerrar ticket"
        is FeatureRoutes.AsyncImageViewer -> "Imagen"
        is Installation.List -> "Instalaciones"
        is FeatureRoutes.Inventory.Issues -> "Pedidos"
        is FeatureRoutes.Inventory.NewIssue -> "Pedir equipos"
        is FeatureRoutes.Inventory.IssueDetail -> "Pedido"
        is FeatureRoutes.Inventory.IssueReport -> "Rendir salida"
        is FeatureRoutes.Inventory.Pickups -> "Recojos"
        is FeatureRoutes.Inventory.FieldPickup -> "Registrar recojo"
        is FeatureRoutes.Inventory.PickupNote -> "No se pudo recoger"
        is Installation.Create -> "Nueva orden de instalación"
        is FeatureRoutes.Plan.List -> "Planes"
        is FeatureRoutes.Outlay.Register -> "Registrar egreso"
        is FeatureRoutes.Outlay.Month -> "Egresos"
        is FeatureRoutes.Outlay.Detail -> "Egreso"
        is FeatureRoutes.Reports -> "Reportes"
        is FeatureRoutes.NetworkMap -> "Mapa de red"
        is FeatureRoutes.OltTools -> "Herramientas OLT"
        is FeatureRoutes.NapDetail -> "Caja NAP"
        else -> DEFAULT_TITLE
    }

    fun shellChrome(type: UserType, route: FeatureRoutes, inventoryEnabled: Boolean = false): ShellChrome {
        val bar = bottomBarFor(type, inventoryEnabled)
        val selected = bar.firstOrNull { it.route == route }
        val isTopLevel = selected != null || route is FeatureRoutes.Home
        return ShellChrome(
            title = selected?.label ?: screenTitle(route),
            showBack = !isTopLevel,
            // Dashboard, the subscription search and the ficha draw their own header, as in the design.
            showTopBar = route !is FeatureRoutes.Dashboard && route !is Subscription.Find && route !is Subscription.Details &&
                route !is SupportTicket.Detail && route !is SupportTicket.Close && route !is SupportTicket.Create && route !is Subscription.Register && route !is Payment.FindPayer &&
                route !is Payment.SearchPayers && route !is Payment.Receipt && route !is Subscription.ChangePlan && route !is Subscription.ChangeNap && route !is Subscription.UpdateLocation && route !is Subscription.DeferCut && route !is Subscription.EditHolder &&
                route !is FeatureRoutes.Outlay.Register && route !is FeatureRoutes.Outlay.Detail &&
                route !is FeatureRoutes.Inventory.Issues && route !is FeatureRoutes.Inventory.IssueDetail && route !is FeatureRoutes.Inventory.IssueReport && route !is FeatureRoutes.Inventory.NewIssue &&
                route !is FeatureRoutes.Inventory.Pickups && route !is FeatureRoutes.Inventory.FieldPickup && route !is FeatureRoutes.Inventory.PickupNote &&
                !(type == UserType.SALES && route is Installation.List),
            bottomBar = if (isTopLevel && bar.size > 1) bar else emptyList(),
            selected = selected,
        )
    }

    /**
     * Where to send the user when the module turns off while «Pedidos» is open: the tab disappears from the bar, so the
     * screen would be left without navigation. Null when nothing has to change (still on, or not answered yet).
     */
    fun redirectWhenModuleOff(type: UserType, route: FeatureRoutes, inventoryEnabled: Boolean, capabilitiesResolved: Boolean): FeatureRoutes? =
        if (route is FeatureRoutes.Inventory.Issues && !inventoryEnabled && capabilitiesResolved) startRouteFor(type) else null
}
