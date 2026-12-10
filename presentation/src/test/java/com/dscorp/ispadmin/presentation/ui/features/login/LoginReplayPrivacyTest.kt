package com.dscorp.ispadmin.presentation.ui.features.login

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.dscorp.ispadmin.observability.ObsReplayPrivacy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The session replay must never record the password while it is shown in plain text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LoginReplayPrivacyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `showing the password pauses the replay and hiding it resumes it`() {
        composeRule.setContent { Login(loginState = LoginState.Empty) }
        composeRule.onNodeWithTag(LoginTestTags.PASSWORD).performTextInput("secreto")
        assertFalse(ObsReplayPrivacy.isSuppressed())

        composeRule.onNodeWithTag(LoginTestTags.PASSWORD_VISIBILITY, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue(ObsReplayPrivacy.isSuppressed())

        composeRule.onNodeWithTag(LoginTestTags.PASSWORD_VISIBILITY, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertFalse(ObsReplayPrivacy.isSuppressed())
    }
}
