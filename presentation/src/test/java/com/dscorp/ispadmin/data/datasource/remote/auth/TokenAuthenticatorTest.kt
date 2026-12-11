package com.dscorp.ispadmin.data.datasource.remote.auth

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.dscorp.ispadmin.di.provideAuthApiService
import io.mockk.spyk
import io.mockk.verify
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

// Pins the single refresh path the app relies on; the Ktor client must not add a second one.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TokenAuthenticatorTest {

    private val server = MockWebServer()
    private val refreshCalls = AtomicInteger()
    private val refreshBodies = CopyOnWriteArrayList<String>()
    private val sessionEventBus = spyk(SessionEventBus())
    private lateinit var prefs: SharedPreferences
    private lateinit var tokenStore: TokenStore
    private lateinit var client: OkHttpClient

    // What the fake Core answers to a refresh, and which access token it accepts.
    @Volatile private var refreshResponse: () -> MockResponse = {
        MockResponse().setBody("""{"accessToken":"new-access","refreshToken":"new-refresh"}""")
    }
    @Volatile private var acceptedToken: String? = "new-access"

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path!!.endsWith("users/token/refresh")) {
                    refreshCalls.incrementAndGet()
                    refreshBodies += request.body.readUtf8()
                    return refreshResponse()
                }
                val sent = request.getHeader("Authorization")
                return if (acceptedToken != null && sent == "Bearer $acceptedToken") {
                    MockResponse().setBody("ok")
                } else {
                    MockResponse().setResponseCode(401)
                }
            }
        }
        server.start()
        val baseUrl = server.url("/ispadmin/").toString()
        prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("token_authenticator_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        prefs.edit()
            .putInt("id", 7)
            .putString("username", "tecnico")
            .putBoolean("remembercbox", true)
            .putInt("biometric_id", 7)
            .putString("biometric_username", "tecnico")
            .commit()
        tokenStore = TokenStore(prefs)
        tokenStore.saveTokens("old-access", "old-refresh")
        client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokenStore, baseUrl))
            .authenticator(TokenAuthenticator(tokenStore, provideAuthApiService(baseUrl), sessionEventBus))
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `an expired access token is refreshed once and the request is retried`() {
        val response = get("ispadmin/subscription/1")

        assertEquals(200, response)
        assertEquals(1, refreshCalls.get())
        assertEquals("""{"refreshToken":"old-refresh"}""", refreshBodies.single())
        assertEquals("new-access", tokenStore.getAccessToken())
        assertEquals("new-refresh", tokenStore.getRefreshToken())
        verify(exactly = 0) { sessionEventBus.notifySessionExpired() }
    }

    @Test
    fun `the old refresh token is kept when the Core does not rotate it`() {
        refreshResponse = { MockResponse().setBody("""{"accessToken":"new-access"}""") }

        assertEquals(200, get("ispadmin/subscription/1"))

        assertEquals("new-access", tokenStore.getAccessToken())
        assertEquals("old-refresh", tokenStore.getRefreshToken())
    }

    @Test
    fun `requests that expire together share a single refresh`() {
        val parallel = 4
        val start = CountDownLatch(1)
        val codes = CopyOnWriteArrayList<Int>()
        val workers = (1..parallel).map { n ->
            thread {
                start.await()
                codes += get("ispadmin/subscription/$n")
            }
        }
        start.countDown()
        workers.forEach { it.join(TimeUnit.SECONDS.toMillis(10)) }

        assertEquals(List(parallel) { 200 }, codes.toList())
        assertEquals(1, refreshCalls.get())
        assertEquals("new-access", tokenStore.getAccessToken())
    }

    @Test
    fun `a rejected refresh closes the session and tells the app`() {
        refreshResponse = { MockResponse().setResponseCode(401) }

        assertEquals(401, get("ispadmin/subscription/1"))

        assertEquals(1, refreshCalls.get())
        assertSessionClosed()
    }

    @Test
    fun `a refresh answer without access token closes the session`() {
        refreshResponse = { MockResponse().setBody("{}") }

        assertEquals(401, get("ispadmin/subscription/1"))

        assertSessionClosed()
    }

    @Test
    fun `without a refresh token the session closes without calling the Core`() {
        tokenStore.saveTokens("old-access", null)

        assertEquals(401, get("ispadmin/subscription/1"))

        assertEquals(0, refreshCalls.get())
        assertSessionClosed()
    }

    @Test
    fun `a fresh token the Core still rejects closes the session after one refresh`() {
        acceptedToken = null

        assertEquals(401, get("ispadmin/subscription/1"))

        assertEquals(1, refreshCalls.get())
        assertSessionClosed()
    }

    private fun get(path: String): Int =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute().use { it.code }

    private fun assertSessionClosed() {
        assertNull(tokenStore.getAccessToken())
        assertNull(tokenStore.getRefreshToken())
        assertFalse(prefs.contains("id"))
        assertFalse(prefs.contains("remembercbox"))
        assertTrue("the biometric copy survives a forced logout", prefs.contains("biometric_id"))
        verify(exactly = 1) { sessionEventBus.notifySessionExpired() }
    }
}
