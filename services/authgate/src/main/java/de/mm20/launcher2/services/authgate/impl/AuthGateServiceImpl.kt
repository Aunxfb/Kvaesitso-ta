package de.mm20.launcher2.services.authgate.impl

import android.content.Context
import android.app.KeyguardManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.authgate.AuthGateService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

internal class AuthGateServiceImpl(
    private val sessionTimeout: Flow<Int>,
    private val gateLaunchEnabled: Flow<Boolean>,
    private val authRequiredKeys: Flow<Set<String>>,
    private val setAuthRequiredAction: (SavableSearchable, Boolean) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) : AuthGateService {

    private var lastAuthorizedAt = 0L

    override fun getAuthRequiredKeys(): Flow<Set<String>> = authRequiredKeys

    override fun setAuthRequired(searchable: SavableSearchable, required: Boolean) {
        setAuthRequiredAction(searchable, required)
    }

    override suspend fun isLaunchGated(searchable: SavableSearchable): Boolean {
        if (searchable !is Application) return false
        if (!gateLaunchEnabled.first()) return false
        return searchable.key in authRequiredKeys.first()
    }

    override suspend fun isAuthorized(): Boolean {
        val timeoutMinutes = sessionTimeout.first()
        if (timeoutMinutes <= 0) return false
        val elapsed = clock() - lastAuthorizedAt
        return elapsed in 0 until timeoutMinutes * 60_000L
    }

    override fun markAuthorized() {
        lastAuthorizedAt = clock()
    }

    override suspend fun requireAuth(context: Context, title: String, subtitle: String?): Boolean {
        if (isAuthorized()) return true

        // DEVICE_CREDENTIAL fallback is only honored by the biometric library on API 28+.
        val authenticators = if (isAtLeastApiLevel(28)) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }

        val canAuthenticate = if (isAtLeastApiLevel(30)) {
            BiometricManager.from(context).canAuthenticate(authenticators) ==
                BiometricManager.BIOMETRIC_SUCCESS
        } else {
            val biometricManager = BiometricManager.from(context)
            val hasBiometric = biometricManager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            val hasDeviceCredential = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
            hasBiometric || hasDeviceCredential
        }
        if (!canAuthenticate) return false

        val activity = context as? FragmentActivity ?: return false
        if (activity.isFinishing || activity.isDestroyed) return false

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val executor = ContextCompat.getMainExecutor(context)
                val callback = object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (cont.isActive) {
                            markAuthorized()
                            cont.resume(true)
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (cont.isActive) {
                            cont.resume(false)
                        }
                    }
                }
                val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                if (subtitle != null) promptInfoBuilder.setSubtitle(subtitle)
                // When DEVICE_CREDENTIAL is not in the authenticator set (API < 28), a
                // negative button is required so the user can cancel the prompt.
                if (isAtLeastApiLevel(28)) {
                    promptInfoBuilder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    promptInfoBuilder
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                        .setNegativeButtonText(context.getString(android.R.string.cancel))
                }
                val promptInfo = promptInfoBuilder.build()
                val prompt = BiometricPrompt(activity, executor, callback)
                prompt.authenticate(promptInfo)
            }
        }
    }
}
