package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import com.dscorp.ispadmin.domain.model.CustomerData
import com.dscorp.ispadmin.domain.model.GeoLocation
import com.dscorp.ispadmin.domain.model.InstallationType
import com.dscorp.ispadmin.domain.model.ServiceStatus
import com.dscorp.ispadmin.domain.model.SubscriptionResume
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class ReferrerOptionMappingTest {

    private fun resume(dni: String, place: String, status: ServiceStatus) = SubscriptionResume(
        id = 40, planName = "Fibra", customerName = "Rosa Quispe", antiquity = "", qualification = "", placeName = place,
        ics = "", lastPaymentDate = null, pendingInvoicesQuantity = 0, totalDebt = 0.0, ipAddress = "",
        customer = CustomerData(subscriptionId = 40, name = "Rosa", lastName = "Quispe Huamán", dni = dni, place = place, address = "", phone = "", email = ""),
        serviceStatus = status, installationType = InstallationType.FIBER, napBox = null, placeId = "1",
        location = mockk<GeoLocation>(relaxed = true),
    )

    @Test
    fun `a search hit shows the name, DNI end, place and status`() {
        assertEquals(
            ReferrerOption(40, "Rosa Quispe Huamán", "DNI ···3388 · La Villa · Activa"),
            resume("71233388", "La Villa", ServiceStatus.ACTIVE).toReferrerOption(),
        )
        assertEquals("La Villa · Cortada", resume("", "La Villa", ServiceStatus.CUT_OFF).toReferrerOption().meta)
    }
}
