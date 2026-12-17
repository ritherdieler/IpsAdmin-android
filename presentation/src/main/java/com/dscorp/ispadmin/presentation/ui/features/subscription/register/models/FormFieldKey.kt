package com.dscorp.ispadmin.presentation.ui.features.subscription.register.models

enum class FormFieldKey {
    FIRST_NAME,
    LAST_NAME,
    DNI,
    ADDRESS,
    PHONE,
    PLAN,
    PLACE,
    ONU,
    NAP_BOX,
    NOTE,
    FACADE_PHOTO,
    HOST_DEVICE,
    EQUIPMENT_CONDITION,
    WIFI_SSID_24,
    WIFI_PASSWORD_24,
    WIFI_SSID_5,
    WIFI_PASSWORD_5,
    LOCATION,
    TV_CPE_KIND,
    ACQUISITION_CHANNEL,
    ACQUISITION_CHANNEL_DETAIL,
    REFERRER;

    /** Asked only when the Core offers the channel catalog; see RegisterSubscriptionFormState.acquisitionChannelFieldKeys. */
    val isAcquisition: Boolean get() = this == ACQUISITION_CHANNEL || this == ACQUISITION_CHANNEL_DETAIL || this == REFERRER

    companion object {
        val blockingForSubmit: List<FormFieldKey> =
            entries.filter {
                it != EQUIPMENT_CONDITION &&
                    it != WIFI_SSID_5 &&
                    it != WIFI_PASSWORD_5 &&
                    it != TV_CPE_KIND &&
                    !it.isAcquisition
            }
    }
}
