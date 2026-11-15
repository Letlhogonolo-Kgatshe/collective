package com.collective.app.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Who fingerprint sign-in will sign in as - shown on the Login screen. */
data class BiometricAccount(val email: String, val displayName: String, val provider: String) {
    val isGoogle: Boolean get() = provider == PROVIDER_GOOGLE

    companion object {
        const val PROVIDER_PASSWORD = "password"
        const val PROVIDER_GOOGLE = "google"
    }
}

/** The fingerprint check passed but the saved sign-in can't be used any more. */
class BiometricKeyInvalidatedException : Exception("Fingerprint sign-in needs to be set up again")

/**
 * Fingerprint/face sign-in for the Login screen.
 *
 * For an email account, its password is encrypted with an AES key kept in
 * the phone's secure hardware (Android Keystore). The key:
 *  - only works straight after a successful *strong* biometric check
 *    (BiometricPrompt hands back the unlocked Cipher);
 *  - is destroyed by Android if a new fingerprint or face is enrolled, so a
 *    finger added later can't open it;
 *  - never leaves the phone - only the encrypted bytes are stored, here.
 * For a Google account nothing secret is needed (Google signs back in to the
 * same account); the email is encrypted instead, so the same biometric check
 * still guards it.
 *
 * Reference: https://developer.android.com/identity/sign-in/biometric-auth
 * Reference: https://developer.android.com/privacy-and-security/keystore
 */
@Singleton
class BiometricCredentialStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun account(): BiometricAccount? {
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        if (prefs.getString(KEY_CIPHERTEXT, null) == null) return null
        return BiometricAccount(email, prefs.getString(KEY_NAME, "").orEmpty(), prefs.getString(KEY_PROVIDER, "").orEmpty())
    }

    val isEnrolled: Boolean get() = account() != null

    /** A Cipher to encrypt with, using a brand-new key. Pass it to BiometricPrompt; save() with what comes back. */
    fun cipherForEnrolment(): Cipher {
        deleteKey()
        return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey()) }
    }

    /** A Cipher to decrypt the saved secret, for BiometricPrompt. Throws [BiometricKeyInvalidatedException] if the key is gone. */
    fun cipherForSignIn(): Cipher {
        val iv = prefs.getString(KEY_IV, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        val key = existingKey()
        if (iv == null || key == null) throw BiometricKeyInvalidatedException()
        return try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            Log.i(TAG, "Biometric key invalidated (fingerprints or face changed) - clearing")
            clear()
            throw BiometricKeyInvalidatedException()
        }
    }

    /** [cipher] must be the one BiometricPrompt returned after authenticating. */
    fun save(cipher: Cipher, account: BiometricAccount, secret: String) {
        val ciphertext = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(KEY_EMAIL, account.email)
            .putString(KEY_NAME, account.displayName)
            .putString(KEY_PROVIDER, account.provider)
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
        Log.i(TAG, "Fingerprint sign-in set up (${account.provider} account)")
    }

    /** [cipher] must be the one BiometricPrompt returned after authenticating. */
    fun readSecret(cipher: Cipher): String {
        val ciphertext = prefs.getString(KEY_CIPHERTEXT, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
            ?: throw BiometricKeyInvalidatedException()
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    /** Turns fingerprint sign-in off: the saved bytes and the key are both deleted. */
    fun clear() {
        prefs.edit().clear().apply()
        deleteKey()
        Log.i(TAG, "Fingerprint sign-in removed")
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore().getKey(KEY_ALIAS, null) as? SecretKey

    private fun deleteKey() {
        runCatching { keyStore().deleteEntry(KEY_ALIAS) }
    }

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Every use needs its own fresh strong-biometric check.
                    setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                } else {
                    @Suppress("DEPRECATION")
                    setUserAuthenticationValidityDurationSeconds(-1)
                }
            }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    private companion object {
        const val TAG = "BiometricCredentials"
        const val PREFS = "biometric_sign_in"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "collective_biometric_sign_in"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_EMAIL = "email"
        const val KEY_NAME = "name"
        const val KEY_PROVIDER = "provider"
        const val KEY_IV = "iv"
        const val KEY_CIPHERTEXT = "ciphertext"
    }
}
