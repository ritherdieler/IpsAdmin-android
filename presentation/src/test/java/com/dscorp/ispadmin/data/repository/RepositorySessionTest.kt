package com.dscorp.ispadmin.data.repository

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.dscorp.ispadmin.data.datasource.remote.RestApiServices
import com.dscorp.ispadmin.data.datasource.remote.SendMessagingCloudApi
import com.dscorp.ispadmin.domain.model.Loging
import com.dscorp.ispadmin.domain.model.User
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

// Pins login and the session layout on disk before the session code moves to the shared module:
// an installed app must still find its session after the update.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RepositorySessionTest {

    private val api: RestApiServices = mockk()
    private lateinit var prefs: SharedPreferences
    private lateinit var repository: Repository

    private val technician = User(
        id = 42,
        name = "ana",
        lastName = "quispe",
        type = User.UserType.TECHNICIAN,
        username = "aquispe",
        password = "hash-1",
        verified = true,
        dni = "12345678",
        email = "ana@example.com",
        phone = "999888777",
        accessToken = "access-1",
        refreshToken = "refresh-1",
    )

    @Before
    fun setUp() {
        prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("repository_session_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        startKoin {
            modules(
                module {
                    single<SharedPreferences> { prefs }
                    single<RestApiServices> { api }
                    single<SendMessagingCloudApi> { mockk() }
                },
            )
        }
        repository = Repository()
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun `there is no session before the first login`() {
        assertNull(repository.getUserSession())
        assertNull(repository.getBiometricUserSession())
        assertFalse(repository.getRememberSessionCheckBoxStatus())
    }

    @Test
    fun `a saved session is read back complete`() = runBlocking {
        repository.saveUserSession(technician, true)

        assertEquals(technician, repository.getUserSession())
        assertEquals(technician, repository.getBiometricUserSession())
        assertTrue(repository.getRememberSessionCheckBoxStatus())
    }

    @Test
    fun `the session is stored under the keys installed apps already use`() = runBlocking {
        repository.saveUserSession(technician, true)

        assertEquals(42, prefs.getInt("id", 0))
        assertEquals("ana", prefs.getString("name", null))
        assertEquals("quispe", prefs.getString("lastname", null))
        assertEquals("aquispe", prefs.getString("username", null))
        assertEquals("hash-1", prefs.getString("password", null))
        assertEquals("12345678", prefs.getString("dni", null))
        assertEquals("ana@example.com", prefs.getString("email", null))
        assertEquals("999888777", prefs.getString("phone", null))
        assertEquals("TECHNICIAN", prefs.getString("type", null))
        assertTrue(prefs.getBoolean("verified", false))
        assertEquals("access-1", prefs.getString("access_token", null))
        assertEquals("refresh-1", prefs.getString("refresh_token", null))
        assertTrue(prefs.getBoolean("remembercbox", false))
        assertEquals(42, prefs.getInt("biometric_id", 0))
        assertEquals("TECHNICIAN", prefs.getString("biometric_type", null))
        assertEquals("aquispe", prefs.getString("biometric_username", null))
        assertEquals("access-1", prefs.getString("biometric_access_token", null))
    }

    @Test
    fun `a session written by an older build is read`() {
        prefs.edit()
            .putInt("id", 9)
            .putString("name", "luis")
            .putString("lastname", "rojas")
            .putString("username", "lrojas")
            .putString("password", "old-hash")
            .putString("type", "SECRETARY")
            .putBoolean("verified", true)
            .commit()

        val session = repository.getUserSession()!!

        assertEquals(9, session.id)
        assertEquals(User.UserType.SECRETARY, session.type)
        assertEquals("lrojas", session.username)
        assertEquals("", session.dni)
        assertNull(session.accessToken)
    }

    @Test
    fun `saving without a remember choice leaves the stored choice alone`() = runBlocking {
        repository.saveUserSession(technician, true)

        repository.saveUserSession(technician.copy(accessToken = "access-2"), null)

        assertTrue(repository.getRememberSessionCheckBoxStatus())
        assertEquals("access-2", repository.getUserSession()!!.accessToken)
    }

    @Test
    fun `closing the session keeps the fingerprint copy`() = runBlocking {
        repository.saveUserSession(technician, true)

        repository.clearUserSession()

        assertNull(repository.getUserSession())
        assertFalse(repository.getRememberSessionCheckBoxStatus())
        assertFalse(prefs.contains("access_token"))
        assertEquals(technician, repository.getBiometricUserSession())
    }

    @Test
    fun `a successful login saves the session with the hash that was sent`() = runBlocking {
        val login = Loging("aquispe", "sent-hash", true)
        coEvery { api.doLoging(login) } returns Response.success(technician.copy(password = ""))

        val user = repository.doLogin(login)

        assertEquals("sent-hash", user.password)
        assertEquals(technician.copy(password = "sent-hash"), repository.getUserSession())
        assertTrue(repository.getRememberSessionCheckBoxStatus())
    }

    @Test
    fun `wrong credentials are reported in Spanish and save nothing`() {
        val login = Loging("aquispe", "bad", false)
        coEvery { api.doLoging(login) } returns Response.error(404, "".toResponseBody(null))

        val error = assertThrows(Exception::class.java) { runBlocking { repository.doLogin(login) } }

        assertEquals("Usuario o Contraseña Incorrecta", error.message)
        assertNull(repository.getUserSession())
    }

    @Test
    fun `a server failure is reported as an unexpected error`() {
        val login = Loging("aquispe", "hash", false)
        coEvery { api.doLoging(login) } returns Response.error(500, "".toResponseBody(null))

        val error = assertThrows(Exception::class.java) { runBlocking { repository.doLogin(login) } }

        assertEquals("Ocurrió un error inesperado, contacte con soporte técnico", error.message)
        assertNull(repository.getUserSession())
    }
}
