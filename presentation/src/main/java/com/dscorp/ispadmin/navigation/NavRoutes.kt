package com.dscorp.ispadmin.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed class NavRoutes {

    @Serializable
    object Splash : NavRoutes()

    @Serializable
    object Features : NavRoutes()

    @Serializable
    object Auth : NavRoutes()

    @Serializable
    sealed class AuthRoutes : NavRoutes() {

        @Serializable //agrego edwin
        object FaceLogin : AuthRoutes()

        @Serializable
        object FaceEnrollment : AuthRoutes()

        @Serializable
        object FaceEnrollmentCredentials : AuthRoutes()

        @Serializable
        object Login : AuthRoutes()

        @Serializable
        object Register : AuthRoutes()
    }


    @Serializable
    sealed class FeatureRoutes : NavRoutes() {
        @Serializable
        object Home : FeatureRoutes()

        @Serializable
        object Dashboard : FeatureRoutes()

        @Serializable
        object Profile : FeatureRoutes()

        @Serializable
        object Reports : FeatureRoutes()

        @Serializable
        object NetworkMap : FeatureRoutes()

        @Serializable
        object OltTools : FeatureRoutes()

        @Serializable
        data class NapDetail(val napId: Int) : FeatureRoutes()

        @Serializable
        object More : FeatureRoutes()

        @Serializable
        data class AsyncImageViewer(val imageUrl: String) : FeatureRoutes()

        @Serializable
        sealed class Subscription : FeatureRoutes() {

            @Serializable
            data class Register(val installationOrderId: Int? = null, val customerId: Int? = null) : Subscription()

            @Serializable
            object Find : Subscription()

            @Serializable
            object PendingSubscriptions : Subscription()

            @Serializable
            data class Details(val subscriptionId: Int, val openCharge: Boolean = false) : Subscription()

            @Serializable
            data class Provisioning(val subscriptionId: Int) : Subscription()

            @Serializable
            data class ChangePlan(val subscriptionId: Int) : Subscription()

            @Serializable
            data class ChangeNap(val subscriptionId: Int) : Subscription()

            @Serializable
            data class UpdateLocation(val subscriptionId: Int) : Subscription()

            @Serializable
            data class DeferCut(val subscriptionId: Int) : Subscription()

            @Serializable
            data class EditHolder(val subscriptionId: Int) : Subscription()

            @Serializable
            data class Migrate(val subscriptionId: Int) : Subscription()

            @Serializable
            data class Edit(val subscriptionId: Int) : Subscription()
        }

        @Serializable
        sealed class Payment : FeatureRoutes() {

            @Serializable
            data class Register(val paymentId: Int) : Payment()

            @Serializable
            data class History(val subscriptionId: Int, val serviceStatus: String) : Payment()

            @Serializable
            data class Detail(val paymentId: String) : Payment()

            @Serializable
            object FindPayer : Payment()

            @Serializable
            object SearchPayers : Payment()

            /** a-caj-05: one receipt of the cash ledger (payment_receipt id). */
            @Serializable
            data class Receipt(val receiptId: Int) : Payment()
        }


        @Serializable
        sealed class Installation : FeatureRoutes() {

            @Serializable
            object List : Installation()

            @Serializable
            object Create : Installation()

            @Serializable
            object Pending : Installation()

            @Serializable
            object Assigned : Installation()

            @Serializable
            object InProgress : Installation()

            @Serializable
            object Closed : Installation()
        }

        @Serializable
        sealed class SupportTicket : FeatureRoutes() {

            @Serializable
            object List : SupportTicket()

            @Serializable
            object Create : SupportTicket()

            @Serializable
            data class Detail(val ticketId: Int) : SupportTicket()

            @Serializable
            data class Close(val ticketId: Int) : SupportTicket()
        }

        @Serializable
        sealed class Inventory : FeatureRoutes() {
            /** «Pedidos» tab: the technician's equipment requests. */
            @Serializable
            object Issues : Inventory()

            /** Request equipment for an installation order (built in the next task). */
            @Serializable
            data class NewIssue(val orderId: Int) : Inventory()

            @Serializable
            data class IssueDetail(val issueId: Long) : Inventory()

            /** «Rendir salida»: what the technician installed and what comes back. */
            @Serializable
            data class IssueReport(val issueId: Long) : Inventory()

            /** «Mis recojos» / «Sin asignar»; [scope] is the name of the ReminderScope of the notification that opened it, if any. */
            @Serializable
            data class Pickups(val scope: String? = null) : Inventory()

            /** «Registrar recojo»: what the technician collected from the customer, for a pickup ticket. */
            @Serializable
            data class FieldPickup(val ticketId: Int) : Inventory()

            /** «No se pudo recoger»: a note-only field report. */
            @Serializable
            data class PickupNote(val ticketId: Int) : Inventory()
        }

        @Serializable
        sealed class Plan : FeatureRoutes() {
            @Serializable
            object List : Plan()
        }

        @Serializable
        sealed class Outlay : FeatureRoutes() {
            @Serializable
            object Register : Outlay()

            @Serializable
            object Month : Outlay()

            /** One outlay of the month; already formatted so it travels as plain arguments. */
            @Serializable
            data class Detail(
                val description: String,
                val amount: String,
                val isFixed: Boolean,
                val category: String,
                val date: String,
                val registeredAt: String,
                val documentCode: String,
                val responsible: String,
                val receiptUrls: List<String>,
            ) : Outlay()

            @Serializable
            data class ImageGalleryViewer(
                val imageUrls: List<String>,
                val selectedIndex: Int
            )

        }

        companion object {
            fun FromString(string: String?): FeatureRoutes {
                // Type-safe routes append arguments as "/{arg}" or "?arg={arg}"; match on the class name only.
                return when (string?.substringBefore("?")?.substringBefore("/")) {
                    Home::class.qualifiedName -> Home
                    Dashboard::class.qualifiedName -> Dashboard
                    Profile::class.qualifiedName -> Profile
                    Reports::class.qualifiedName -> Reports
                    NetworkMap::class.qualifiedName -> NetworkMap
                    OltTools::class.qualifiedName -> OltTools
                    NapDetail::class.qualifiedName -> NapDetail(0)
                    More::class.qualifiedName -> More
                    Plan.List::class.qualifiedName -> Plan.List
                    AsyncImageViewer::class.qualifiedName -> AsyncImageViewer("")

                    Subscription.Register::class.qualifiedName -> Subscription.Register(0)
                    Subscription.Find::class.qualifiedName -> Subscription.Find
                    Subscription.PendingSubscriptions::class.qualifiedName -> Subscription.PendingSubscriptions
                    Subscription.Details::class.qualifiedName -> Subscription.Details(0)
                    Subscription.Provisioning::class.qualifiedName,
                    "${Subscription.Provisioning::class.qualifiedName}/{subscriptionId}" -> Subscription.Provisioning(0)
                    Subscription.ChangePlan::class.qualifiedName -> Subscription.ChangePlan(0)
                    Subscription.ChangeNap::class.qualifiedName -> Subscription.ChangeNap(0)
                    Subscription.UpdateLocation::class.qualifiedName -> Subscription.UpdateLocation(0)
                    Subscription.DeferCut::class.qualifiedName -> Subscription.DeferCut(0)
                    Subscription.EditHolder::class.qualifiedName -> Subscription.EditHolder(0)
                    Subscription.Migrate::class.qualifiedName -> Subscription.Migrate(0)
                    Subscription.Edit::class.qualifiedName -> Subscription.Edit(0)

                    Payment.Register::class.qualifiedName -> Payment.Register(0)
                    Payment.History::class.qualifiedName -> Payment.History(0, "")
                    Payment.Detail::class.qualifiedName -> Payment.Detail("")
                    Payment.FindPayer::class.qualifiedName -> Payment.FindPayer
                    Payment.SearchPayers::class.qualifiedName -> Payment.SearchPayers
                    Payment.Receipt::class.qualifiedName -> Payment.Receipt(0)

                    Installation.List::class.qualifiedName -> Installation.List
                    Installation.Create::class.qualifiedName -> Installation.Create
                    Installation.Pending::class.qualifiedName -> Installation.Pending
                    Installation.Assigned::class.qualifiedName -> Installation.Assigned
                    Installation.InProgress::class.qualifiedName -> Installation.InProgress
                    Installation.Closed::class.qualifiedName -> Installation.Closed

                    Inventory.Issues::class.qualifiedName -> Inventory.Issues
                    Inventory.NewIssue::class.qualifiedName -> Inventory.NewIssue(0)
                    Inventory.IssueDetail::class.qualifiedName -> Inventory.IssueDetail(0)
                    Inventory.IssueReport::class.qualifiedName -> Inventory.IssueReport(0)
                    Inventory.Pickups::class.qualifiedName -> Inventory.Pickups()
                    Inventory.FieldPickup::class.qualifiedName -> Inventory.FieldPickup(0)
                    Inventory.PickupNote::class.qualifiedName -> Inventory.PickupNote(0)

                    SupportTicket.List::class.qualifiedName -> SupportTicket.List
                    SupportTicket.Create::class.qualifiedName -> SupportTicket.Create
                    SupportTicket.Detail::class.qualifiedName -> SupportTicket.Detail(0)
                    SupportTicket.Close::class.qualifiedName -> SupportTicket.Close(0)

                    Outlay.Register::class.qualifiedName -> Outlay.Register
                    Outlay.Month::class.qualifiedName -> Outlay.Month
                    Outlay.Detail::class.qualifiedName -> Outlay.Detail("", "", false, "", "", "", "", "", emptyList())
                    else -> Home // Default case
                }
            }

        }
    }
}
