package com.dscorp.ispadmin.presentation.ui.features.main

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PendingInventoryNavigationTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val holder = PendingInventoryNavigation()

    @Test
    fun keepsTheTapTargetUntilConsumed() {
        holder.readFrom(PendingInventoryNavigation.tapIntent(app, InventoryTarget("open_pickups", ReminderScope.ALL)))

        assertEquals(InventoryTarget("open_pickups", ReminderScope.ALL), holder.target.value)
        holder.consume()
        assertNull(holder.target.value)
    }

    @Test
    fun anIntentWithoutATargetLeavesTheHolderUntouched() {
        holder.request(InventoryTarget("open_pickups", ReminderScope.OWN))

        holder.readFrom(Intent(app, MainActivity::class.java))
        holder.readFrom(null)

        assertEquals(InventoryTarget("open_pickups", ReminderScope.OWN), holder.target.value)
    }

    @Test
    fun takingFromAnIntentStripsItSoARecreatedActivityDoesNotReplayIt() {
        val intent = PendingInventoryNavigation.tapIntent(app, InventoryTarget("open_pickups", ReminderScope.OWN))

        holder.takeFrom(intent)
        assertEquals(InventoryTarget("open_pickups", ReminderScope.OWN), holder.target.value)
        holder.consume()
        holder.takeFrom(intent)

        assertNull(PendingInventoryNavigation.targetFrom(intent))
        assertNull(holder.target.value)
    }

    @Test
    fun theTapReusesAnOpenMainActivity() {
        val flags = PendingInventoryNavigation.tapIntent(app, InventoryTarget("open_pickups", null)).flags

        assertEquals(Intent.FLAG_ACTIVITY_SINGLE_TOP, flags and Intent.FLAG_ACTIVITY_SINGLE_TOP)
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP, flags and Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
