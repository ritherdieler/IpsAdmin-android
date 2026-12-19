package com.dscorp.ispadmin.di

import com.dscorp.ispadmin.data.datasource.remote.InventoryApiService
import com.dscorp.ispadmin.data.repository.InventoryRepository
import com.dscorp.ispadmin.data.repository.InventoryRepositoryImpl
import com.dscorp.ispadmin.presentation.ui.features.main.PendingInventoryNavigation
import org.koin.dsl.module
import retrofit2.Retrofit

val inventoryModule = module {
    single { get<Retrofit>().create(InventoryApiService::class.java) }
    single<InventoryRepository> { InventoryRepositoryImpl(get()) }
    single { PendingInventoryNavigation() }
}
