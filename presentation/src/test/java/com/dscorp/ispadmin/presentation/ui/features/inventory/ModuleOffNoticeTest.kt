package com.dscorp.ispadmin.presentation.ui.features.inventory

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h1600dp")
class ModuleOffNoticeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun moduleOffShowsNotice() {
        compose.setContent { MaterialTheme { ModuleOffNotice() } }

        compose.onNodeWithText("El almacén está apagado").assertExists()
        compose.onNodeWithText(MODULE_OFF_MESSAGE).assertExists()
    }
}
