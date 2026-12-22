package com.dscorp.ispadmin.presentation.ui.features.inventory.pickups

import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.di.inventoryModule
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.core.parameter.parametersOf

/** The pickup ViewModels resolve with their nullable parameters (scope and user may be absent). */
class InventoryModuleKoinTest {
    private val koin = koinApplication {
        allowOverride(true)
        modules(inventoryModule, module {
            single<CoroutineDispatcher>(named("mainImmediate")) { Dispatchers.Unconfined }
            single<InventoryRepository> { mockk() }
        })
    }.koin

    @Test
    fun resolvesWithNullableParameters() {
        assertNotNull(koin.get<PickupListViewModel> { parametersOf(null, null, null) })
        assertNotNull(koin.get<PickupListViewModel> { parametersOf(ReminderScope.ALL, User.UserType.ADMIN, 3) })
        assertNotNull(koin.get<FieldPickupViewModel> { parametersOf(3415, null) })
        assertNotNull(koin.get<FieldPickupViewModel> { parametersOf(3415, 7) })
        assertNotNull(koin.get<PickupNoteViewModel> { parametersOf(3415) })
        assertNotNull(koin.get<PickupTicketBlockViewModel> { parametersOf(3415) })
    }
}
