package com.dscorp.ispadmin.presentation.fcm

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import com.dscorp.ispadmin.presentation.ui.features.main.PendingInventoryNavigation
import com.dscorp.ispadmin.presentation.ui.features.main.MainActivity
import com.dscorp.ispadmin.presentation.ui.features.supportTicket.list.TicketActivity
import com.google.firebase.messaging.RemoteMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Warehouse reminders and alerts, and the grouped pickup notice, as the Core sends them. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class InventoryReminderHandlerTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val notifications
        get() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
    private val engines = mutableListOf<FakeEngine>()

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        VoiceAnnouncer.setInstanceForTesting(
            VoiceAnnouncer(log = {}) { onReady -> FakeEngine(onReady).also(engines::add) }
        )
    }

    @After
    fun tearDown() = VoiceAnnouncer.setInstanceForTesting(null)

    @Test
    fun reminderShowsNotificationAndSpeaks() {
        receive(reminder(scope = "OWN", title = "Recordatorio: tienes 3 recojos pendientes", speech = "Tienes 3 recojos pendientes."))
        engines.single().finishStart()

        val shown = notifications.allNotifications.single()
        assertEquals("Recordatorio: tienes 3 recojos pendientes", shown.title())
        assertEquals(listOf("Tienes 3 recojos pendientes."), engines.single().spoken)
    }

    @Test
    fun reminderWithoutSpeechReadsTheMessage() {
        receive(reminder(scope = "ALL", speech = null, message = "Hay 5 recojos."))
        engines.single().finishStart()

        assertEquals(listOf("Hay 5 recojos."), engines.single().spoken)
    }

    @Test
    fun reminderSpeaksQueuedWhileEngineStarts() {
        receive(reminder(scope = "OWN", speech = "Tienes 2 recojos pendientes."))

        assertEquals(1, notifications.allNotifications.size)
        assertEquals(emptyList<String>(), engines.single().spoken)

        engines.single().finishStart()

        assertEquals(listOf("Tienes 2 recojos pendientes."), engines.single().spoken)
    }

    @Test
    fun reminderReplacesPreviousNotification() {
        receive(reminder(scope = "OWN", title = "Primero", speech = "Primero."))
        receive(reminder(scope = "OWN", title = "Segundo", speech = "Segundo."))
        engines.single().finishStart()

        assertEquals(listOf("Segundo"), notifications.allNotifications.map { it.title() })
        // One engine, texts queued one after the other: the voice never overlaps.
        assertEquals(1, engines.size)
        assertEquals(listOf("Primero.", "Segundo."), engines.single().spoken)
    }

    @Test
    fun ownScopeOpensMyPickups() {
        receive(reminder(scope = "OWN"))

        val tap = shadowOf(notifications.allNotifications.single().contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, tap.component?.className)
        val target = PendingInventoryNavigation.targetFrom(tap)
        assertEquals("open_pickups", target?.action)
        assertEquals(ReminderScope.OWN, target?.scope)
    }

    @Test
    fun allScopeOpensUnassignedPickups() {
        receive(reminder(scope = "ALL"))

        val tap = shadowOf(notifications.allNotifications.single().contentIntent).savedIntent
        assertEquals(ReminderScope.ALL, PendingInventoryNavigation.targetFrom(tap)?.scope)
    }

    @Test
    fun alertDoesNotSpeak() {
        receive(push(type = "INVENTORY_ALERT", id = "inventory-minimum-stock", title = "Stock mínimo", data = """{"action":"open_articles"}""", speech = null))

        assertEquals("Stock mínimo", notifications.allNotifications.single().title())
        assertEquals(0, engines.size)
    }

    @Test
    fun alertAndReminderKeepSeparateNotifications() {
        receive(reminder(scope = "OWN"))
        receive(push(type = "INVENTORY_ALERT", id = "inventory-minimum-stock", title = "Stock mínimo", data = null, speech = null))

        assertEquals(2, notifications.allNotifications.size)
    }

    @Test
    fun unknownTypeStillHandledByDefault() {
        receive(push(type = "GENERAL", id = "1", title = "Aviso general", data = null, speech = null))
        receive(push(type = "SOMETHING_NEW_FROM_CORE", id = "2", title = "Nuevo", data = null, speech = null))

        assertEquals(listOf("Aviso general"), notifications.allNotifications.map { it.title() })
    }

    @Test
    fun groupedPickupNoticeOpensPickupsNotATicket() {
        receive(
            push(
                type = "ASSISTANCE_TICKET", id = "inventory-pickups", title = "3 recojos nuevos",
                message = "Hay 3 recojos nuevos.", data = """{"action":"open_pickups"}""",
                speech = "Hay 3 recojos nuevos", from = "/topics/${FcmTopics.ASSISTANCE_TICKET}",
            )
        )
        engines.single().finishStart()

        val shown = notifications.allNotifications.single()
        assertEquals("3 recojos nuevos", shown.title())
        val tap = shadowOf(shown.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, tap.component?.className)
        assertEquals("open_pickups", PendingInventoryNavigation.targetFrom(tap)?.action)
        assertNull(PendingInventoryNavigation.targetFrom(tap)?.scope)
        assertEquals(listOf("Hay 3 recojos nuevos"), engines.single().spoken)
    }

    @Test
    fun groupedPickupNoticeDoesNotReuseTheFirstTicketNotificationId() {
        receive(ticket(id = "1", title = "Ticket uno"))
        receive(
            push(
                type = "ASSISTANCE_TICKET", id = "inventory-pickups", title = "2 recojos nuevos",
                data = """{"action":"open_pickups"}""", speech = null, from = "/topics/${FcmTopics.ASSISTANCE_TICKET}",
            )
        )

        assertEquals(setOf("Ticket uno", "2 recojos nuevos"), notifications.allNotifications.map { it.title() }.toSet())
    }

    @Test
    fun otherNonNumericTicketIdKeepsTodaysBehaviour() {
        receive(ticket(id = "abc", title = "Ticket raro"))

        val tap = shadowOf(notifications.allNotifications.single().contentIntent).savedIntent
        assertEquals(TicketActivity::class.java.name, tap.component?.className)
        assertEquals("abc", tap.getStringExtra(com.dscorp.ispadmin.presentation.ui.features.supportTicket.list.TICKET_ID))
    }

    @Test
    fun reminderWithoutScopeDefaultsToOwn() {
        receive(push(type = "INVENTORY_REMINDER", id = "inventory-pickup-reminder", title = "R", data = """{"action":"open_pickups"}""", speech = null))

        val tap = shadowOf(notifications.allNotifications.single().contentIntent).savedIntent
        assertEquals(ReminderScope.OWN, PendingInventoryNavigation.targetFrom(tap)?.scope)
    }

    @Test
    fun normalAssistanceTicketPushIsUnchanged() {
        receive(ticket(id = "42", title = "Nuevo Ticket | Prioridad Alta"))
        engines.single().finishStart()

        val shown = notifications.allNotifications.single()
        assertEquals("Nuevo Ticket | Prioridad Alta", shown.title())
        val tap = shadowOf(shown.contentIntent).savedIntent
        assertEquals(TicketActivity::class.java.name, tap.component?.className)
        assertEquals("42", tap.getStringExtra(com.dscorp.ispadmin.presentation.ui.features.supportTicket.list.TICKET_ID))
        assertNotEquals(null, notifications.getNotification(42))
        assertEquals(listOf("Se ha registrado un nuevo ticket de asistencia"), engines.single().spoken)
    }

    private fun ticket(id: String, title: String) = push(
        type = "ASSISTANCE_TICKET", id = id, title = title, data = null, speech = null,
        from = "/topics/${FcmTopics.ASSISTANCE_TICKET}",
    )

    private fun reminder(scope: String, title: String = "Recordatorio", message: String = "Mensaje", speech: String? = "Tienes recojos pendientes.") =
        push(
            type = "INVENTORY_REMINDER", id = "inventory-pickup-reminder", title = title, message = message,
            data = """{"action":"open_pickups","scope":"$scope"}""", speech = speech,
        )

    private fun receive(message: RemoteMessage) {
        Robolectric.buildService(CloudMessagingService::class.java).create().get().onMessageReceived(message)
    }

    /** `data` travels as a JSON string inside `body`, exactly as the Core sends it. */
    private fun push(
        type: String, id: String, title: String, data: String?, speech: String?,
        message: String = "Mensaje", from: String = "token",
    ): RemoteMessage {
        val dataField = data?.let { ""","data":"${it.replace("\"", "\\\"")}"""" }.orEmpty()
        val speechField = speech?.let { ""","speech":"$it"""" }.orEmpty()
        val body = """{"id":"$id","title":"$title","type":"$type","message":"$message"$dataField$speechField}"""
        return RemoteMessage(Bundle().apply {
            putString("from", from)
            putString("body", body)
        })
    }

    private fun Notification.title(): String? = extras.getString("android.title")

    private class FakeEngine(private val onReady: (Boolean) -> Unit) : SpeechEngine {
        val spoken = mutableListOf<String>()
        fun finishStart() = onReady(true)
        override fun speak(text: String): Boolean { spoken += text; return true }
        override fun shutdown() = Unit
    }
}
