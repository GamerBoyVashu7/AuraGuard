package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.AuraRepository
import com.example.hardware.AlarmAudioPlayer
import com.example.hardware.DeviceTelemetryManager
import com.example.security.EncryptedVaultManager
import com.example.security.VaultPreferencesState
import com.example.security.attemptAutoSignIn
import com.example.security.authStateFlow
import com.example.security.configureAppCheck
import com.example.security.signOut
import com.example.ui.AuraGuardAppShell
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.AuraGuardTheme
import com.example.viewmodel.AiAdvisorViewModel
import com.example.viewmodel.AuraMainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object AuraGuardContextHolder {
    lateinit var appContext: Context
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AuraGuardContextHolder.appContext = applicationContext
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val vaultManager = remember { EncryptedVaultManager(context.applicationContext) }
            val telemetryManager = remember { DeviceTelemetryManager(context.applicationContext) }
            val alarmPlayer = remember { AlarmAudioPlayer(context.applicationContext) }
            val repository = remember { AuraRepository(context.applicationContext) }
            val credentialManager = remember { CredentialManager.create(context) }

            val vaultState by vaultManager.vaultStateFlow.collectAsStateWithLifecycle(
                initialValue = VaultPreferencesState()
            )
            val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
                initialValue = Firebase.auth.currentUser
            )
            var splashSettled by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                telemetryManager.ensureNotificationChannels()
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { splashSettled = true },
                    onUnauthenticated = { splashSettled = true },
                    scope = scope
                )
                delay(750L)
                splashSettled = true
            }

            AuraGuardTheme(darkTheme = vaultState.darkThemeEnabled) {
                when {
                    !splashSettled -> {
                        SplashScreen()
                    }
                    !vaultState.onboardingCompleted -> {
                        OnboardingScreen(
                            onComplete = {
                                scope.launch {
                                    vaultManager.markOnboardingCompleted()
                                }
                            }
                        )
                    }
                    currentUser == null -> {
                        AuthScreen(onAuthSuccess = {})
                    }
                    else -> {
                        val user = currentUser!!
                        key(user.uid) {
                            val mainViewModel: AuraMainViewModel = viewModel(
                                key = "aura_main_${user.uid}",
                                factory = viewModelFactory {
                                    initializer {
                                        AuraMainViewModel(
                                            repository = repository,
                                            vaultManager = vaultManager,
                                            telemetryManager = telemetryManager,
                                            alarmPlayer = alarmPlayer,
                                            currentUserId = user.uid
                                        )
                                    }
                                }
                            )
                            val aiAdvisorViewModel: AiAdvisorViewModel = viewModel(
                                key = "aura_ai_${user.uid}"
                            )
                            AuraGuardAppShell(
                                currentUserId = user.uid,
                                mainViewModel = mainViewModel,
                                aiAdvisorViewModel = aiAdvisorViewModel,
                                onSignOut = {
                                    signOut(credentialManager = credentialManager, scope = scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
