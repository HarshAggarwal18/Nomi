package io.github.harshaggarwal18.nomi.panel

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Unlocks private thoughts with the phone's own lock: fingerprint, face, or the screen-lock
 * PIN, pattern or password as a fallback. Nomi never sees or stores any of these.
 *
 * What it protects: private thoughts are hidden from anyone using or looking at your unlocked
 * phone, in the list, notifications and messages. What it does not do: encrypt the words.
 * They sit in Nomi's private storage like everything else, which other apps cannot read.
 */
class PrivateLock(private val activity: FragmentActivity) {

    /** False when the phone has no screen lock at all, so there is nothing to unlock with. */
    fun canUse(): Boolean =
        BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun unlock(onUnlocked: () -> Unit, onFailed: (String?) -> Unit = {}) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    onFailed(if (cancelled) null else errString.toString())
                }
                // A single wrong finger is not final: the prompt lets the person try again.
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock private thoughts")
                .setSubtitle("Use your fingerprint, face or screen lock")
                .setAllowedAuthenticators(AUTHENTICATORS)
                .setConfirmationRequired(false)
                .build()
        )
    }

    companion object {
        // Weak biometrics plus the screen lock works on every Android version Nomi supports.
        const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    }
}
