package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProdObsAppInfoTest {

    @Test
    fun prodSeMarcaComoProduction() {
        assertThat(AppObsAppInfo().environment()).isEqualTo("production")
    }
}
