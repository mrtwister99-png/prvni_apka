package cz.knendlik.finapp.system

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

/** Odemknutí appky otiskem nebo PINem (zámkem obrazovky) telefonu. */
class Lock(
    private val activity: Activity,
    private val onError: (String) -> Unit,
) {
    fun unlock(onSuccess: () -> Unit) {
        val manager = activity.getSystemService(BiometricManager::class.java)
        val allowed = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager == null || manager.canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            onError("Nejdřív si nastav zámek obrazovky telefonu.")
            return
        }
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle("Odemknout knendlik")
            .setAllowedAuthenticators(allowed)
            .build()
        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onError("Odemknutí zrušeno.")
                }
            },
        )
    }
}
