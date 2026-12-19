package com.dscorp.ispadmin.presentation.ui.features.main

import com.dscorp.ispadmin.domain.model.User.UserType
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryTapRoutingTest {
    private val target = InventoryTarget("open_pickups", ReminderScope.ALL)
    private val pending = PendingInventoryNavigation().also { it.request(target) }
    private val enabled = MutableStateFlow(false)
    private val resolved = MutableStateFlow(false)
    private val navigated = mutableListOf<InventoryTarget>()

    @Test
    fun tapWaitsForSlowCapabilities() = runTest {
        val job = launch { routeInventoryTap(pending, enabled, resolved) { navigated += it } }
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(emptyList<InventoryTarget>(), navigated)
        assertNotNull(pending.target.value)

        launch { delay(30_000); enabled.value = true; resolved.value = true }
        advanceUntilIdle()
        assertEquals(listOf(target), navigated)
        assertNull(pending.target.value)
        job.join()
    }

    @Test
    fun tapDroppedWhenInventoryResolvedOff() = runTest {
        resolved.value = true
        routeInventoryTap(pending, enabled, resolved) { navigated += it }
        assertEquals(emptyList<InventoryTarget>(), navigated)
        assertNull(pending.target.value)
    }

    @Test
    fun tapDroppedWhenModuleOffAnswerResolves() = runTest {
        val job = launch { routeInventoryTap(pending, enabled, resolved) { navigated += it } }
        runCurrent()
        assertNotNull(pending.target.value)
        resolved.value = true // what a MODULE_DISABLED answer does in the repository
        advanceUntilIdle()
        assertNull(pending.target.value)
        assertEquals(emptyList<InventoryTarget>(), navigated)
        job.join()
    }

    @Test
    fun tapKeptWhenCapabilitiesFail() = runTest {
        // A failed read never flips `resolved`: the tap stays pending until a later refresh answers.
        val job = launch { routeInventoryTap(pending, enabled, resolved) { navigated += it } }
        advanceTimeBy(120_000)
        runCurrent()
        assertNotNull(pending.target.value)
        assertEquals(emptyList<InventoryTarget>(), navigated)
        job.cancel()
        assertNotNull(pending.target.value)
    }

    @Test
    fun onlyRolesWithPickupAccessOpenTheList() {
        val allowed = setOf(UserType.ADMIN, UserType.SECRETARY, UserType.TECHNICIAN)
        UserType.entries.forEach { assertEquals(it.name, it in allowed, canOpenPickups(it)) }
        assertEquals(false, canOpenPickups(null))
    }
}
