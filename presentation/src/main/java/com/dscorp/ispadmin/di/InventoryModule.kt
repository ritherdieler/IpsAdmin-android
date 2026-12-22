package com.dscorp.ispadmin.di

import com.dscorp.ispadmin.data.datasource.remote.InventoryApiService
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.data.repository.InventoryRepositoryImpl
import com.dscorp.ispadmin.presentation.ui.features.main.PendingInventoryNavigation
import com.dscorp.ispadmin.presentation.ui.features.home.RepositoryFieldGateway
import com.dscorp.ispadmin.presentation.ui.features.inventory.issues.IssueDetailViewModel
import com.dscorp.ispadmin.presentation.ui.features.inventory.issues.IssueReportViewModel
import com.dscorp.ispadmin.presentation.ui.features.inventory.issues.NewIssueViewModel
import com.dscorp.ispadmin.presentation.ui.features.inventory.issues.IssuesViewModel
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.model.inventory.ReminderScope
import com.dscorp.ispadmin.presentation.ui.features.inventory.pickups.FieldPickupViewModel
import com.dscorp.ispadmin.presentation.ui.features.inventory.pickups.PickupListViewModel
import com.dscorp.ispadmin.presentation.ui.features.inventory.pickups.PickupNoteViewModel
import com.dscorp.ispadmin.presentation.ui.features.inventory.pickups.PickupTicketBlockViewModel
import kotlinx.coroutines.CoroutineDispatcher
import org.koin.core.qualifier.named
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module
import retrofit2.Retrofit

val inventoryModule = module {
    single { get<Retrofit>().create(InventoryApiService::class.java) }
    single<InventoryRepository> { InventoryRepositoryImpl(get()) }
    single { PendingInventoryNavigation() }
    viewModel { IssuesViewModel(get(), RepositoryFieldGateway(get(), get(), get()), get<CoroutineDispatcher>(named("mainImmediate"))) { java.time.Instant.now() } }
    viewModel { (issueId: Long) -> IssueDetailViewModel(issueId, get(), get<CoroutineDispatcher>(named("mainImmediate"))) }
    viewModel { (issueId: Long) -> IssueReportViewModel(issueId, get(), get<CoroutineDispatcher>(named("mainImmediate"))) }
    viewModel { (orderId: Int) -> NewIssueViewModel(orderId, get(), RepositoryFieldGateway(get(), get(), get()), get<CoroutineDispatcher>(named("mainImmediate"))) }
    viewModel { (ticketId: Int) -> PickupTicketBlockViewModel(ticketId, get(), get<CoroutineDispatcher>(named("mainImmediate"))) }
    viewModel { (ticketId: Int, userId: Int?) -> FieldPickupViewModel(ticketId, userId, get(), get<CoroutineDispatcher>(named("mainImmediate"))) }
    viewModel { (ticketId: Int) -> PickupNoteViewModel(ticketId, get(), get<CoroutineDispatcher>(named("mainImmediate"))) }
    viewModel { (scope: ReminderScope?, role: User.UserType?, userId: Int?) -> PickupListViewModel(scope, role, userId, get(), get<CoroutineDispatcher>(named("mainImmediate"))) }
}
