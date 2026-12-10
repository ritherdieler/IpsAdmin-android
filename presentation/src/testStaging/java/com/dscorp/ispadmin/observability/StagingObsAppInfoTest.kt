package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StagingObsAppInfoTest {

    @Test
    fun stagingNoSeMarcaComoLocal() {
        assertThat(AppObsAppInfo().environment()).isEqualTo("staging")
    }
}
