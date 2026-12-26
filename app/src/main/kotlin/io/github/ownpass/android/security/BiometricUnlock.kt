package io.github.ownpass.android.security

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.ChecksSdkIntAtLeast
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Optionally keeps a copy of the vault key, wrapped by an Android Keystore key that only works after a biometric check
 * and dies when new biometrics are enrolled (crypto-spec 8). The person can also allow the screen lock: then the pattern,
 * PIN or password of the phone opens the key too. The copy never leaves this phone.
 */
class BiometricUnlock(context: Context) {
    private val preferences = context.getSharedPreferences("biometric", Context.MODE_PRIVATE)
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    fun isEnabledFor(accountId: String) = preferences.getString("account", null) == accountId

    /** Whether the screen lock of the phone opens the copy too. */
    val allowsScreenLock get() = preferences.getBoolean("screenLock", false)

    fun disable() {
        preferences.edit().clear().apply()
        keyStore.deleteEntry(ALIAS)
        keyStore.deleteEntry(SCREEN_LOCK_ALIAS)
    }

    /** Forgets the copy when it belongs to another account than the one that just logged in. */
    fun keepOnlyFor(accountId: String) {
        val owner = preferences.getString("account", null)
        if (owner != null && owner != accountId) disable()
    }

    /**
     * [screenLock] needs [SCREEN_LOCK_SUPPORTED]. The other kind of unlock has a key of its own, so it keeps working
     * when this one is cancelled.
     */
    fun enable(
        activity: Activity,
        accountId: String,
        vaultKey: ByteArray,
        screenLock: Boolean,
        onDone: (String?) -> Unit,
    ) {
        val cipher = try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey(screenLock)) }
        } catch (e: Exception) {
            return onDone(
                if (screenLock) "Set up a screen lock in Android first."
                else "Set up a fingerprint or face unlock in Android first.",
            )
        }
        val title = if (screenLock) "Turn on screen lock unlock" else "Turn on biometric unlock"
        prompt(activity, title, "Cancel", screenLock, cipher, onDone) { unlocked ->
            try {
                unlocked.updateAAD(accountId.toByteArray())
                val data = unlocked.doFinal(vaultKey)
                preferences.edit()
                    .putString("account", accountId)
                    .putString("data", Base64.encodeToString(data, Base64.NO_WRAP))
                    .putString("iv", Base64.encodeToString(unlocked.iv, Base64.NO_WRAP))
                    .putBoolean("screenLock", screenLock)
                    .apply()
                keyStore.deleteEntry(alias(!screenLock))
                onDone(null)
            } catch (e: GeneralSecurityException) {
                onDone("Unlocking without your password could not be turned on.")
            }
        }
    }

    /** [onError] gets null when the person chose to type the password instead. */
    fun unlock(activity: Activity, accountId: String, onError: (String?) -> Unit, onKey: (ByteArray) -> Unit) {
        val reset = "Quick unlock was reset. Enter your password."
        val screenLock = allowsScreenLock
        val cipher = try {
            val iv = Base64.decode(preferences.getString("iv", null), Base64.NO_WRAP)
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, keyStore.getKey(alias(screenLock), null) as SecretKey, GCMParameterSpec(128, iv))
            }
        } catch (e: Exception) {
            disable()
            return onError(reset)
        }
        prompt(activity, "Unlock OwnPass", "Use password", screenLock, cipher, onError) { unlocked ->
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

    private fun alias(screenLock: Boolean) = if (screenLock) SCREEN_LOCK_ALIAS else ALIAS

    private fun createKey(screenLock: Boolean): SecretKey {
        val builder = KeyGenParameterSpec.Builder(alias(screenLock), KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (screenLock && SCREEN_LOCK_SUPPORTED) {
            // Zero seconds: every use of the key asks again.
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        }
        val spec = builder.build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    private fun prompt(
        activity: Activity,
        title: String,
        refuse: String,
        screenLock: Boolean,
        cipher: Cipher,
        onError: (String?) -> Unit,
        onSuccess: (Cipher) -> Unit,
    ) {
        val builder = BiometricPrompt.Builder(activity).setTitle(title)
        if (screenLock && SCREEN_LOCK_SUPPORTED) {
            // Android allows no button of our own next to the screen lock: going back closes the prompt.
            builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
        } else {
            builder.setNegativeButton(refuse, activity.mainExecutor) { _, _ -> onError(null) }
        }
        builder.build()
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

    companion object {
        /** Android 11 is the first that can tie a key to either a biometric check or the screen lock. */
        @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.R)
        val SCREEN_LOCK_SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        private const val ALIAS = "ownpass-unlock"
        private const val SCREEN_LOCK_ALIAS = "ownpass-unlock-screen-lock"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
