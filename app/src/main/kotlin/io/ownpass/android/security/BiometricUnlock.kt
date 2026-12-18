package io.ownpass.android.security

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Optionally keeps the master password, encrypted with a Keystore key that only
 * works after a biometric check and dies when new biometrics are enrolled.
 */
class BiometricUnlock(context: Context) {
    private val preferences = context.getSharedPreferences("biometric", Context.MODE_PRIVATE)
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    val isEnabled get() = preferences.contains("data")

    fun disable() {
        preferences.edit().clear().apply()
        keyStore.deleteEntry(ALIAS)
    }

    fun enable(activity: Activity, password: String, onDone: (String?) -> Unit) {
        val cipher = try {
            keyStore.deleteEntry(ALIAS)
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey()) }
        } catch (e: Exception) {
            return onDone("Set up a fingerprint or face unlock in Android first.")
        }
        prompt(activity, "Enable biometric unlock", cipher, onDone) { unlocked ->
            val data = unlocked.doFinal(password.toByteArray())
            preferences.edit()
                .putString("data", Base64.encodeToString(data, Base64.NO_WRAP))
                .putString("iv", Base64.encodeToString(unlocked.iv, Base64.NO_WRAP))
                .apply()
            onDone(null)
        }
    }

    fun unlock(activity: Activity, onError: (String?) -> Unit, onPassword: (String) -> Unit) {
        val cipher = try {
            val iv = Base64.decode(preferences.getString("iv", null), Base64.NO_WRAP)
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, keyStore.getKey(ALIAS, null) as SecretKey, GCMParameterSpec(128, iv))
            }
        } catch (e: Exception) {
            disable()
            return onError("Biometric unlock was reset. Enter your password.")
        }
        prompt(activity, "Unlock OwnPass", cipher, onError) { unlocked ->
            val data = Base64.decode(preferences.getString("data", null), Base64.NO_WRAP)
            onPassword(String(unlocked.doFinal(data)))
        }
    }

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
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
        cipher: Cipher,
        onError: (String?) -> Unit,
        onSuccess: (Cipher) -> Unit,
    ) {
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setNegativeButton("Use password", activity.mainExecutor) { _, _ -> onError(null) }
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
                        onError(errString.toString())
                    }
                },
            )
    }

    private companion object {
        const val ALIAS = "ownpass-unlock"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
