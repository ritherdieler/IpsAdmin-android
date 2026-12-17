package com.dscorp.ispadmin.presentation.ui.features.subscription.register.models

const val CHANNEL_OTHER = "OTHER"
const val CHANNEL_REFERRAL = "REFERRAL"
const val CHANNEL_FIELD_SALES = "FIELD_SALES"

/** Whether the Core offers the acquisition channel catalog; older Cores have none and the channel is not asked. */
enum class ChannelCatalogStatus { LOADING, READY, UNAVAILABLE }

/** One entry of GET /subscription/acquisition-channels. */
data class ChannelOption(val code: String, val label: String)

/** The customer who recommended the new one, as the search shows it. */
data class ReferrerOption(val subscriptionId: Int, val name: String, val meta: String)

/** What the registration sends to the Core about how the customer arrived. */
data class AcquisitionFields(val channel: String?, val detail: String?, val referredBySubscriptionId: Int?)
