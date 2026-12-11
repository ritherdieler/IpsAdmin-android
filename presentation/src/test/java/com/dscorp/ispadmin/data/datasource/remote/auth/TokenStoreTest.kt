package com.dscorp.ispadmin.data.datasource.remote.auth

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Pins the on-disk keys: installed apps keep their session only while these names stay the same.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TokenStoreTest {

    private lateinit var prefs: SharedPreferences
    private lateinit var store: TokenStore

    @Before
    fun setUp() {
        prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("token_store_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        store = TokenStore(prefs)
    }

    @Test
    fun `has no tokens before the first login`() {
        assertNull(store.getAccessToken())
        assertNull(store.getRefreshToken())
    }

    @Test
    fun `keeps the tokens under the access_token and refresh_token keys`() {
        store.saveTokens("access-1", "refresh-1")

        assertEquals("access-1", prefs.getString("access_token", null))
        assertEquals("refresh-1", prefs.getString("refresh_token", null))
        assertEquals("access-1", store.getAccessToken())
        assertEquals("refresh-1", store.getRefreshToken())
    }

    @Test
    fun `reads tokens written by the session code`() {
        prefs.edit().putString("access_token", "from-login").putString("refresh_token", "from-login-r").commit()

        assertEquals("from-login", store.getAccessToken())
        assertEquals("from-login-r", store.getRefreshToken())
    }

    @Test
    fun `clearing the session removes every session key and keeps the biometric copy`() {
        val sessionKeys = listOf(
            "id", "name", "lastname", "username", "password", "dni", "email", "phone",
            "type", "verified", "access_token", "refresh_token", "remembercbox",
        )
        prefs.edit().apply {
            putInt("id", 7)
            putBoolean("verified", true)
            putBoolean("remembercbox", true)
            sessionKeys.filterNot { it in setOf("id", "verified", "remembercbox") }.forEach { putString(it, "x") }
            putInt("biometric_id", 7)
            putString("biometric_username", "tecnico")
            putString("biometric_access_token", "bio-access")
            putString("theme_mode", "DARK")
        }.commit()

        store.clearSession()

        sessionKeys.forEach { assertFalse("$it should be removed", prefs.contains(it)) }
        assertEquals(7, prefs.getInt("biometric_id", 0))
        assertEquals("tecnico", prefs.getString("biometric_username", null))
        assertEquals("bio-access", prefs.getString("biometric_access_token", null))
        assertTrue(prefs.contains("theme_mode"))
    }
}
