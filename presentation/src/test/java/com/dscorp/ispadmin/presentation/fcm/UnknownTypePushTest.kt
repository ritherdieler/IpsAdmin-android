package com.dscorp.ispadmin.presentation.fcm

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.messaging.RemoteMessage
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Pushes whose type the app does not know must never crash the FCM service. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class UnknownTypePushTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val notifications
        get() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)

    @Before
    fun grantNotifications() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `the Core's WhatsApp inbound alert shows its notification`() {
        val service = Robolectric.buildService(CloudMessagingService::class.java).create().get()

        service.onMessageReceived(push(type = "WHATSAPP_INBOUND", title = "WhatsApp: asesor requerido"))

        assertEquals(
            listOf("WhatsApp: asesor requerido"),
            notifications.allNotifications.map { it.extras.getString("android.title") },
        )
    }

    @Test
    fun `a push with a type the app does not know is ignored without crashing`() {
        val service = Robolectric.buildService(CloudMessagingService::class.java).create().get()

        service.onMessageReceived(push(type = "SOMETHING_NEW_FROM_CORE", title = "Nuevo"))

        assertEquals(0, notifications.allNotifications.size)
    }

    @Test
    fun `a push without a type is ignored without crashing`() {
        val service = Robolectric.buildService(CloudMessagingService::class.java).create().get()

        service.onMessageReceived(push(type = null, title = "Sin tipo"))

        assertEquals(0, notifications.allNotifications.size)
    }

    private fun push(type: String?, title: String): RemoteMessage {
        val typeField = type?.let { """"type":"$it",""" }.orEmpty()
        val body = """{"id":"51999888777","title":"$title",$typeField""" +
            """"message":"Cliente espera atención por WhatsApp.","topic":"${FcmTopics.FCM_SECRETARY_TOPIC}"}"""
        return RemoteMessage(Bundle().apply {
            putString("from", "/topics/${FcmTopics.FCM_SECRETARY_TOPIC}")
            putString("body", body)
        })
    }
}
