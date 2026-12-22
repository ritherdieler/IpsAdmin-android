package com.dscorp.ispadmin.presentation.ui.features.installationorders

import com.dscorp.ispadmin.data.model.InstallationOrderStatus
import com.dscorp.ispadmin.domain.model.InstallationOrder
import com.dscorp.ispadmin.domain.model.User
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestMaterialsAccessTest {
    private val tech = User(id = 7, type = User.UserType.TECHNICIAN)
    private fun order(technicianId: Int?, status: InstallationOrderStatus) =
        InstallationOrder(id = 1, technician = technicianId?.let { User(id = it) }, status = status)

    @Test
    fun onlyMyOpenOrders() {
        assertTrue(canRequestMaterials(tech, order(7, InstallationOrderStatus.EN_CURSO)))
        assertTrue(canRequestMaterials(tech, order(7, InstallationOrderStatus.SOLICITADO)))
        assertFalse(canRequestMaterials(tech, order(8, InstallationOrderStatus.EN_CURSO)))
        assertFalse(canRequestMaterials(tech, order(null, InstallationOrderStatus.EN_CURSO)))
        assertFalse(canRequestMaterials(tech, order(7, InstallationOrderStatus.CERRADO)))
        assertFalse(canRequestMaterials(tech, order(7, InstallationOrderStatus.CANCELADO)))
        assertFalse(canRequestMaterials(User(id = 7, type = User.UserType.ADMIN), order(7, InstallationOrderStatus.EN_CURSO)))
    }
}
