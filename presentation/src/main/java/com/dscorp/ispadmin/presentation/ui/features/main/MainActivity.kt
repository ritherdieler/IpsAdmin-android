package com.dscorp.ispadmin.presentation.ui.features.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.dscorp.ispadmin.domain.model.User
import com.dscorp.ispadmin.domain.usecase.UpdateDeviceTokenUseCase
import com.dscorp.ispadmin.navigation.IpsAdminNavHost
import com.dscorp.ispadmin.presentation.fcm.FcmTopics
import com.dscorp.ispadmin.presentation.fcm.updateFcmToken
import com.dscorp.ispadmin.presentation.theme.MyTheme
import com.dscorp.ispadmin.presentation.theme.LocalThemeMode
import com.dscorp.ispadmin.presentation.theme.ThemePreferences
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.dscorp.ispadmin.presentation.ui.features.main.permissions.FcmTopicManager
import com.dscorp.ispadmin.presentation.ui.semantics.TestTagResourceIdRoot
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import com.dscorp.ispadmin.data.repository.InventoryRepository
import org.koin.android.ext.android.inject

class MainActivity : FragmentActivity() {

    private lateinit var fcmTopicManager: FcmTopicManager
    private val viewModel: MainActivityViewModel by inject()
    private val firebaseAnalytics: FirebaseAnalytics by inject()
    private val updateDeviceTokenUseCase: UpdateDeviceTokenUseCase by inject()
    private val themePreferences: ThemePreferences by inject()
    private val inventoryRepository: InventoryRepository by inject()
    private val pendingInventoryNavigation: PendingInventoryNavigation by inject()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only a fresh launch: a recreated activity would replay a tap that was already consumed.
        if (savedInstanceState == null) pendingInventoryNavigation.takeFrom(intent)
        checkNotificationPermission()
        fcmTopicManager = FcmTopicManager(FirebaseMessaging.getInstance())
        setupUserProfile()

        updateFcmToken()
        lifecycleScope.launch { inventoryRepository.refreshCapabilities() }

        setContent {
            val themeMode by themePreferences.mode.collectAsState()
            CompositionLocalProvider(LocalThemeMode provides themeMode) {
                MyTheme {
                    TestTagResourceIdRoot {
                        IpsAdminNavHost(
                            onSessionStarted = ::onSessionStarted,
                            onSessionEnded = fcmTopicManager::unsubscribeFromRoleTopics,
                        )
                    }
                }
            }
        }


    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingInventoryNavigation.takeFrom(intent)
    }

    private fun updateFcmToken() {
        viewModel.getCurrentUser()?.let(::registerDeviceToken)
    }

    private fun registerDeviceToken(user: User) {
        lifecycleScope.launch {
            updateFcmToken(
                context = this@MainActivity,
                user = user,
                updateDeviceTokenUseCase = updateDeviceTokenUseCase
            )
        }
    }

    // A fresh login does not recreate the activity, so onCreate never sees this user.
    private fun onSessionStarted(user: User) {
        firebaseAnalytics.setUserId(user.id.toString())
        applyUserConfiguration(user)
        registerDeviceToken(user)
        lifecycleScope.launch { inventoryRepository.refreshCapabilities() }
        lifecycleScope.launch { viewModel.reportPendingTelemetry() }
    }

    private fun setupUserProfile() {
        // Suscribirse al tema común para todos los usuarios
        FirebaseMessaging.getInstance().subscribeToTopic(FcmTopics.FCM_ALL_TOPIC)

        viewModel.user?.let { user ->
            firebaseAnalytics.setUserId(user.id.toString())

            // Aplicar configuración de permisos y suscripción a tópicos FCM
            applyUserConfiguration(user)

            // Aquí podríamos volver a habilitar la navegación inicial si se desea
            // navigateToInitialDestination(user)
        }
    }

    private fun applyUserConfiguration(user: User) {
        // Configurar suscripciones FCM
        user.type?.let(fcmTopicManager::subscribeToTopicsForUserType)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun checkNotificationPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                PERMISSION_CODE
            )
        }
    }


}

const val PERMISSION_CODE = 1001