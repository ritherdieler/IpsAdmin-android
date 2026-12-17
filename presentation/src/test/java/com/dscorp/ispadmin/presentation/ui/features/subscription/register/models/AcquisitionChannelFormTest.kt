package com.dscorp.ispadmin.presentation.ui.features.subscription.register.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcquisitionChannelFormTest {

    private val rosa = ReferrerOption(subscriptionId = 40, name = "Rosa Quispe", meta = "DNI ···3388 · La Villa · Activa")
    private val ready = RegisterSubscriptionFormState(
        channelCatalog = ChannelCatalogStatus.READY,
        channelOptions = listOf(ChannelOption("REFERRAL", "Referido por un cliente"), ChannelOption("OTHER", "Otro")),
    )

    @Test
    fun `without the Core catalog the channel is not asked`() {
        val form = RegisterSubscriptionFormState()
        assertEquals(ChannelCatalogStatus.UNAVAILABLE, form.channelCatalog)
        assertNull(form.validate(FormFieldKey.ACQUISITION_CHANNEL))
        assertFalse(FormFieldKey.ACQUISITION_CHANNEL in wizardFieldsFor(RegisterSubscriptionWizardStep.CLIENT_LOCATION, form))
        assertEquals(AcquisitionFields(null, null, null), form.acquisitionFields())
    }

    @Test
    fun `the channel is required once the catalog loaded and waits while it loads`() {
        assertEquals("Elige cómo llegó el cliente", ready.validate(FormFieldKey.ACQUISITION_CHANNEL))
        assertEquals(
            "Cargando los canales; espera un momento",
            RegisterSubscriptionFormState(channelCatalog = ChannelCatalogStatus.LOADING).validate(FormFieldKey.ACQUISITION_CHANNEL),
        )
        assertTrue(FormFieldKey.ACQUISITION_CHANNEL in wizardFieldsFor(RegisterSubscriptionWizardStep.CLIENT_LOCATION, ready))
    }

    @Test
    fun `other asks which channel`() {
        val other = ready.copy(acquisitionChannel = "OTHER")
        assertEquals("Escribe cuál fue el canal", other.validate(FormFieldKey.ACQUISITION_CHANNEL_DETAIL))
        assertTrue(FormFieldKey.ACQUISITION_CHANNEL_DETAIL in wizardFieldsFor(RegisterSubscriptionWizardStep.CLIENT_LOCATION, other))
        val filled = other.copy(acquisitionChannelDetail = "  Feria de Huacho ")
        assertNull(filled.validate(FormFieldKey.ACQUISITION_CHANNEL_DETAIL))
        assertEquals(AcquisitionFields("OTHER", "Feria de Huacho", null), filled.acquisitionFields())
    }

    @Test
    fun `a referral asks who referred the customer`() {
        val referral = ready.copy(acquisitionChannel = "REFERRAL")
        assertEquals("Elige al cliente que lo refirió", referral.validate(FormFieldKey.REFERRER))
        assertTrue(FormFieldKey.REFERRER in wizardFieldsFor(RegisterSubscriptionWizardStep.CLIENT_LOCATION, referral))
        val chosen = referral.copy(referrer = rosa, acquisitionChannelDetail = "sobra")
        assertNull(chosen.validate(FormFieldKey.REFERRER))
        assertEquals(AcquisitionFields("REFERRAL", null, 40), chosen.acquisitionFields())
    }

    @Test
    fun `another channel sends neither detail nor referrer`() {
        val whatsapp = ready.copy(acquisitionChannel = "WHATSAPP", acquisitionChannelDetail = "x", referrer = rosa)
        assertNull(whatsapp.validate(FormFieldKey.REFERRER))
        assertNull(whatsapp.validate(FormFieldKey.ACQUISITION_CHANNEL_DETAIL))
        assertEquals(AcquisitionFields("WHATSAPP", null, null), whatsapp.acquisitionFields())
    }
}
