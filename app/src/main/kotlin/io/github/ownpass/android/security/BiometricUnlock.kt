package io.github.ownpass.android.security

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Optionally keeps a copy of the vault key, wrapped by an Android Keystore key that only works after a biometric check
 * and dies when new biometrics are enrolled (crypto-spec 8). The copy never leaves this phone.
 */
class BiometricUnlock(context: Context) {
    private val preferences = context.getSharedPreferences("biometric", Context.MODE_PRIVATE)
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    fun isEnabledFor(accountId: String) = preferences.getString("account", null) == accountId

    fun disable() {
        preferences.edit().clear().apply()
        keyStore.deleteEntry(ALIAS)
    }

    /** Forgets the copy when it belongs to another account than the one that just logged in. */
    fun keepOnlyFor(accountId: String) {
        val owner = preferences.getString("account", null)
        if (owner != null && owner != accountId) disable()
    }

    fun enable(activity: Activity, accountId: String, vaultKey: ByteArray, onDone: (String?) -> Unit) {
        val cipher = try {
            disable()
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey()) }
        } catch (e: Exception) {
            return onDone("Set up a fingerprint or face unlock in Android first.")
        }
        prompt(activity, "Turn on biometric unlock", "Cancel", cipher, onDone) { unlocked ->
            try {
                unlocked.updateAAD(accountId.toByteArray())
                val data = unlocked.doFinal(vaultKey)
                preferences.edit()
                    .putString("account", accountId)
                    .putString("data", Base64.encodeToString(data, Base64.NO_WRAP))
                    .putString("iv", Base64.encodeToString(unlocked.iv, Base64.NO_WRAP))
                    .apply()
                onDone(null)
            } catch (e: GeneralSecurityException) {
                onDone("Biometric unlock could not be turned on.")
            }
        }
    }

    /** [onError] gets null when the person chose to type the password instead. */
    fun unlock(activity: Activity, accountId: String, onError: (String?) -> Unit, onKey: (ByteArray) -> Unit) {
        val reset = "Biometric unlock was reset. Enter your password."
        val cipher = try {
            val iv = Base64.decode(preferences.getString("iv", null), Base64.NO_WRAP)
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, keyStore.getKey(ALIAS, null) as SecretKey, GCMParameterSpec(128, iv))
            }
        } catch (e: Exception) {
            disable()
            return onError(reset)
        }
        prompt(activity, "Unlock OwnPass", "Use password", cipher, onError) { unlocked ->
            val key = try {
                unlocked.updateAAD(accountId.toByteArray())
                unlocked.doFinal(Base64.decode(preferences.getString("data", null), Base64.NO_WRAP))
            } catch (e: Exception) {
                disable()
                null
            }
            if (key == null) onError(reset) else onKey(key)
        }
    }

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    private fun prompt(
        activity: Activity,
        title: String,
        refuse: String,
        cipher: Cipher,
        onError: (String?) -> Unit,
        onSuccess: (Cipher) -> Unit,
    ) {
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setNegativeButton(refuse, activity.mainExecutor) { _, _ -> onError(null) }
            .build()
            .authenticate(
                BiometricPrompt.CryptoObject(cipher),
                CancellationSignal(),
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onSuccess(result.cryptoObject!!.cipher!!)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        // Walking away from the prompt is not an error to show.
                        val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        onError(errString.toString().takeUnless { cancelled })
                    }
                },
            )
    }

    private companion object {
        const val ALIAS = "ownpass-unlock"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
