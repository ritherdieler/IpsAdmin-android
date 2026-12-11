package com.dscorp.ispadmin.presentation.ui.features.login

import com.dscorp.ispadmin.data.extensions.encryptWithSHA384
import com.dscorp.ispadmin.data.repository.IRepository
import com.dscorp.ispadmin.domain.model.Loging
import com.dscorp.ispadmin.domain.model.User
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelLoginTest {

    private val testDispatcher = StandardTestDispatcher()
    private val repository: IRepository = mockk(relaxed = true)
    private val technician = User(id = 42, username = "aquispe", type = User.UserType.TECHNICIAN, verified = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = LoginViewModel(repository, observabilityClient = mockk(relaxed = true))

    @Test
    fun `login sends the SHA-384 of the password, never the password`() = runTest(testDispatcher) {
        coEvery { repository.doLogin(any()) } returns technician
        val viewModel = viewModel()

        viewModel.doLogin(LoginForm(username = "aquispe", password = "secreto", checkedState = true))
        advanceUntilIdle()

        coVerify(exactly = 1) {
            repository.doLogin(Loging("aquispe", "secreto".encryptWithSHA384(), true))
        }
        assertEquals(LoginState.LoginSuccess(technician), viewModel.loginRequestFlow.value)
    }

    @Test
    fun `an unverified account is not let in`() = runTest(testDispatcher) {
        val unverified = technician.copy(verified = false)
        coEvery { repository.doLogin(any()) } returns unverified
        val viewModel = viewModel()

        viewModel.doLogin(LoginForm("aquispe", "secreto"))
        advanceUntilIdle()

        assertEquals(LoginState.UnverifiedAccount(unverified), viewModel.loginRequestFlow.value)
    }

    @Test
    fun `a failed login shows the message from the repository`() = runTest(testDispatcher) {
        coEvery { repository.doLogin(any()) } throws Exception("Usuario o Contraseña Incorrecta")
        val viewModel = viewModel()

        viewModel.doLogin(LoginForm("aquispe", "mala"))
        advanceUntilIdle()

        assertEquals(LoginState.Error("Usuario o Contraseña Incorrecta"), viewModel.loginRequestFlow.value)
    }

    @Test
    fun `an incomplete form does not call the Core`() = runTest(testDispatcher) {
        val viewModel = viewModel()

        viewModel.doLogin(LoginForm(username = "aquispe", password = ""))
        viewModel.doLogin(LoginForm(username = "", password = "secreto"))
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.doLogin(any()) }
        assertEquals(LoginState.Empty, viewModel.loginRequestFlow.value)
    }

    @Test
    fun `a remembered session is restored on start`() {
        every { repository.getRememberSessionCheckBoxStatus() } returns true
        every { repository.getUserSession() } returns technician

        assertEquals(Pair(true, technician), viewModel().checkSessionStatus())
    }

    @Test
    fun `no session is restored when the user did not ask to be remembered`() {
        every { repository.getRememberSessionCheckBoxStatus() } returns false
        every { repository.getUserSession() } returns technician

        assertEquals(Pair(false, null), viewModel().checkSessionStatus())
    }

    @Test
    fun `no session is restored when the remembered one is gone`() {
        every { repository.getRememberSessionCheckBoxStatus() } returns true
        every { repository.getUserSession() } returns null

        assertEquals(Pair(false, null), viewModel().checkSessionStatus())
    }

    @Test
    fun `fingerprint login restores the saved user as a remembered session`() = runTest(testDispatcher) {
        every { repository.getBiometricUserSession() } returns technician
        val viewModel = viewModel()

        viewModel.loginWithSavedSession()
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.saveUserSession(technician, true) }
        assertEquals(LoginState.LoginSuccess(technician), viewModel.loginRequestFlow.value)
    }

    @Test
    fun `fingerprint login without a saved user asks for a normal login first`() = runTest(testDispatcher) {
        every { repository.getBiometricUserSession() } returns null
        val viewModel = viewModel()

        viewModel.loginWithSavedSession()
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.saveUserSession(any(), any()) }
        assertEquals(
            LoginState.Error("Primero inicia sesion con usuario y contrasena o reconocimiento facial."),
            viewModel.loginRequestFlow.value,
        )
    }
}
