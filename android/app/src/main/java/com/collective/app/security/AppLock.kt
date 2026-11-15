package com.collective.app.security

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.collective.app.data.repository.SettingsRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton

enum class LockState { CHECKING, LOCKED, UNLOCKED }

/**
 * Settings -> "Also lock when the app reopens" (an option on top of
 * fingerprint sign-in). When it's on and someone is signed in, the app locks on a cold start and after it has been in the
 * background for more than [RELOCK_AFTER_MS]; the lock screen sits over the
 * app until the phone's own biometric check passes. Quick switches (a
 * language change recreating the activity, glancing at a message) don't relock.
 *
 * The fingerprint/face never reaches the app - Android's BiometricPrompt
 * only reports success or failure.
 *
 * Reference: https://developer.android.com/identity/sign-in/biometric-auth
 */
@Singleton
class AppLock @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val firebaseAuth: FirebaseAuth,
    private val credentialStore: BiometricCredentialStore,
) {
    private val _state = MutableStateFlow(LockState.CHECKING)
    val state: StateFlow<LockState> = _state.asStateFlow()

    private var checkedSinceLaunch = false
    private var backgroundedAt: Long? = null

    /** MainActivity.onStart. */
    suspend fun onForeground(now: Long = System.currentTimeMillis()) {
        val lock = shouldLock(
            // The reopen lock is an extra on top of fingerprint sign-in, so it needs that set up too.
            enabled = settingsRepository.biometricLock.first() && credentialStore.isEnrolled,
            signedIn = firebaseAuth.currentUser != null,
            coldStart = !checkedSinceLaunch,
            awayMs = backgroundedAt?.let { now - it },
        )
        checkedSinceLaunch = true
        backgroundedAt = null
        when {
            lock -> {
                Log.i(TAG, "App locked - waiting for biometric unlock")
                _state.value = LockState.LOCKED
            }
            _state.value != LockState.LOCKED -> _state.value = LockState.UNLOCKED
        }
    }

    /** MainActivity.onStop. */
    fun onBackground(now: Long = System.currentTimeMillis()) {
        backgroundedAt = now
    }

    fun unlock() {
        Log.i(TAG, "Unlocked with biometrics")
        _state.value = LockState.UNLOCKED
    }

    /** Signing out (or turning the lock off) removes the lock. */
    fun clear() {
        _state.value = LockState.UNLOCKED
    }

    companion object {
        private const val TAG = "AppLock"
        const val RELOCK_AFTER_MS = 60_000L

        fun shouldLock(enabled: Boolean, signedIn: Boolean, coldStart: Boolean, awayMs: Long?): Boolean =
            enabled && signedIn && (coldStart || (awayMs != null && awayMs > RELOCK_AFTER_MS))
    }
}

/** Thin wrapper over BiometricPrompt. Uses Class 2 ("weak") biometrics so face unlock counts on most phones. */
object Biometrics {
    private const val AUTHENTICATORS = BIOMETRIC_WEAK

    /** True if the phone has a fingerprint or face enrolled that the app may use. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Fingerprint sign-in needs *strong* (Class 3) biometrics - the only kind
     * Android lets unlock a Keystore key. Most fingerprint sensors qualify;
     * many face unlocks don't.
     */
    fun isStrongAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /** Like [prompt], but unlocks [cipher] - on success the unlocked Cipher is handed back. */
    fun promptWithCipher(
        activity: FragmentActivity,
        cipher: Cipher,
        title: String,
        subtitle: String,
        negativeText: String,
        onSuccess: (Cipher) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val unlocked = result.cryptoObject?.cipher
                    if (unlocked != null) onSuccess(unlocked) else onError("The fingerprint check didn't unlock the key")
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText(negativeText)
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build(),
            BiometricPrompt.CryptoObject(cipher),
        )
    }

    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeText: String,
        onSuccess: () -> Unit,
        onNegative: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) onNegative()
                    else if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_CANCELED) {
                        onError(errString.toString())
                    }
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText(negativeText)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
        )
    }
}

/** The Activity behind a Compose context (it may be wrapped, e.g. for the per-app language). */
tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
