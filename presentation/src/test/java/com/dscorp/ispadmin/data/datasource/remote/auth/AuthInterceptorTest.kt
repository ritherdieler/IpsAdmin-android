package com.dscorp.ispadmin.data.datasource.remote.auth

import io.mockk.every
import io.mockk.mockk
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class AuthInterceptorTest {

    private val server = MockWebServer()
    private val tokenStore: TokenStore = mockk()
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server.start()
        every { tokenStore.getAccessToken() } returns "access-1"
        client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokenStore, server.url("/ispadmin/").toString()))
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `adds the bearer token to protected paths`() {
        assertEquals("Bearer access-1", authorizationSentTo("ispadmin/subscription/1"))
    }

    @Test
    fun `sends no token to the public auth paths`() {
        listOf(
            "ispadmin/users/login",
            "ispadmin/users/login/face",
            "ispadmin/users/login/face/photo",
            "ispadmin/users/token/refresh",
            "ispadmin/app/check_version",
            "ispadmin/fcm/save-token",
        ).forEach { path ->
            assertNull("$path must stay public", authorizationSentTo(path))
        }
    }

    @Test
    fun `sends no token to webhook paths`() {
        assertNull(authorizationSentTo("ispadmin/whatsapp/webhook/events"))
    }

    @Test
    fun `sends no token when nobody is logged in`() {
        every { tokenStore.getAccessToken() } returns null
        assertNull(authorizationSentTo("ispadmin/subscription/1"))

        every { tokenStore.getAccessToken() } returns "  "
        assertNull(authorizationSentTo("ispadmin/subscription/1"))
    }

    @Test
    fun `sends no token to another host`() {
        val otherHostClient = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokenStore, "https://api.gigafiberperu.tech/ispadmin/"))
            .build()
        server.enqueue(MockResponse())

        otherHostClient.newCall(Request.Builder().url(server.url("ispadmin/subscription/1")).build())
            .execute().close()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    private fun authorizationSentTo(path: String): String? {
        server.enqueue(MockResponse())
        client.newCall(Request.Builder().url(server.url(path)).build()).execute().close()
        return server.takeRequest().getHeader("Authorization")
    }
}
