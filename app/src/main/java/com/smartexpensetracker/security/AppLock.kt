package com.smartexpensetracker.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.edit

/**
 * Optional lock: the app asks for the phone's fingerprint, face, PIN, pattern or password when it
 * opens and after it has been in the background for a while. Uses Android's own prompt, so no
 * secret is ever stored by the app.
 */
object AppLock {
    private const val PREFS = "security"
    private const val KEY = "app_lock"
    /** Lock again after this long in the background. */
    const val RELOCK_AFTER_MS = 30_000L

    fun isEnabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setEnabled(context: Context, enabled: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, enabled) }

    /** The lock needs a screen lock on the phone to check against. */
    fun isAvailable(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    /**
     * Asks the user to confirm it is them. Android 11+ shows the system prompt (biometrics or the
     * screen lock); older versions open the screen-lock confirmation through [credentialLauncher],
     * whose result the caller passes back.
     */
    fun authenticate(
        activity: ComponentActivity,
        credentialLauncher: ActivityResultLauncher<Intent>,
        onResult: (Boolean) -> Unit
    ) {
        if (!isAvailable(activity)) {
            onResult(true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val prompt = BiometricPrompt.Builder(activity)
                    .setTitle("Unlock Pennywise")
                    .setSubtitle("Confirm it's you to see your finances")
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                    .build()
                prompt.authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
                })
                return
            } catch (e: RuntimeException) {
                // Some phones refuse the system prompt: fall back to the screen-lock confirmation.
            }
        }
        confirmScreenLock(activity, credentialLauncher, onResult)
    }

    private fun confirmScreenLock(
        activity: ComponentActivity,
        credentialLauncher: ActivityResultLauncher<Intent>,
        onResult: (Boolean) -> Unit
    ) {
        val keyguard = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        @Suppress("DEPRECATION")
        val intent = keyguard.createConfirmDeviceCredentialIntent("Unlock Pennywise", "Confirm it's you to see your finances")
        if (intent == null) {
            onResult(true)
            return
        }
        try {
            credentialLauncher.launch(intent)
        } catch (e: RuntimeException) {
            onResult(false)
        }
    }
}
