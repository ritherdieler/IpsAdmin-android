package com.dscorp.ispadmin.config

import com.dscorp.ispadmin.BuildConfig
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StagingEndpointConfigTest {

    @Test
    fun `staging flavor usa el Core de staging y reporta a obs-hub`() {
        assertThat(BuildConfig.BASE_URL)
            .isEqualTo("https://api-staging.gigafiberperu.tech/ispadmin-staging/")
        assertThat(BuildConfig.OBS_BASE_URL)
            .isEqualTo("https://hub-api.gigafiberperu.tech/")
    }
}
