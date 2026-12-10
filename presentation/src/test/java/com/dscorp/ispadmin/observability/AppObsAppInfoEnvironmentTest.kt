package com.dscorp.ispadmin.observability

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppObsAppInfoEnvironmentTest {

    @Test
    fun stagingEnviaStaging() {
        assertThat(AppObsAppInfo.environmentFor("staging")).isEqualTo("staging")
    }

    @Test
    fun prodEnviaProduction() {
        assertThat(AppObsAppInfo.environmentFor("prod")).isEqualTo("production")
    }

    @Test
    fun devEnviaLocal() {
        assertThat(AppObsAppInfo.environmentFor("dev")).isEqualTo("local")
    }
}
