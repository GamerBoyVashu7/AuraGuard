package com.example.hardware

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.security.findActivity

object BiometricHelper {
    fun canAuthenticate(context: Context): Boolean {
        val mgr = BiometricManager.from(context)
        val res = mgr.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.BIOMETRIC_STRONG
        )
        return res == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptBiometricUnlock(
        context: Context,
        title: String = "AuraGuard Security Verification",
        subtitle: String = "Authenticate to unlock your protected security vault",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findActivity() as? FragmentActivity
        if (activity == null) {
            onError("Biometric prompt requires an active FragmentActivity.")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        onError(errString.toString())
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Use Vault PIN")
            .build()
        prompt.authenticate(info)
    }
}
