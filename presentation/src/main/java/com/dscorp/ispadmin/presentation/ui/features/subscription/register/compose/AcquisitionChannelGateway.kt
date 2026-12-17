package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import com.dscorp.ispadmin.data.datasource.remote.AcquisitionChannelApi
import com.dscorp.ispadmin.domain.model.ServiceStatus
import com.dscorp.ispadmin.domain.model.SubscriptionResume
import com.dscorp.ispadmin.domain.usecase.subscription.SearchSubscriptionsUseCase
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelOption
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption

/** What the registration needs to ask how the customer arrived and who referred them. */
interface AcquisitionChannelGateway {
    suspend fun channels(): List<ChannelOption>
    suspend fun searchReferrers(query: String): List<ReferrerOption>
}

class ApiAcquisitionChannelGateway(
    private val api: AcquisitionChannelApi,
    private val searchSubscriptions: SearchSubscriptionsUseCase,
) : AcquisitionChannelGateway {
    override suspend fun channels(): List<ChannelOption> =
        api.channels().filter { it.code.isNotBlank() }.map { ChannelOption(it.code, it.label.ifBlank { it.code }) }

    override suspend fun searchReferrers(query: String): List<ReferrerOption> =
        searchSubscriptions(query, page = 0, size = REFERRER_RESULTS).getOrThrow().items.map { it.toReferrerOption() }

    private companion object {
        const val REFERRER_RESULTS = 5
    }
}

internal fun SubscriptionResume.toReferrerOption(): ReferrerOption {
    val fullName = listOf(customer.name, customer.lastName).filter { it.isNotBlank() }.joinToString(" ")
    val status = when (serviceStatus) {
        ServiceStatus.ACTIVE -> "Activa"
        ServiceStatus.CUT_OFF -> "Cortada"
        ServiceStatus.CANCELLED -> "Cancelada"
        ServiceStatus.UNKNOWN -> null
    }
    val meta = listOfNotNull(
        customer.dni.trim().takeIf { it.length >= DNI_TAIL }?.let { "DNI ···${it.takeLast(DNI_TAIL)}" },
        placeName.ifBlank { customer.place }.takeIf { it.isNotBlank() },
        status,
    ).joinToString(" · ")
    return ReferrerOption(subscriptionId = id, name = fullName.ifBlank { customerName }, meta = meta)
}

private const val DNI_TAIL = 4
