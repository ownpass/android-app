package io.ownpass.android.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The OwnPass encryption format, as written by the Chrome extension:
 * hex(HMAC-SHA256("aes" + iv + ciphertext)) followed by base64(iv + ciphertext).
 * PBKDF2-SHA256 (salted with the IV) yields the AES-256-CBC key and the HMAC key.
 * The parameters are fixed by the format: changing them breaks the other clients.
 */
object VaultCrypto {
    private const val ITERATIONS = 5000
    private const val IV_BYTES = 16
    private const val KEY_BYTES = 32
    private const val HMAC_HEX_CHARS = 64

    fun encrypt(password: String, plainText: String): String {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val (aesKey, hmacKey) = deriveKeys(password, iv)
        val payload = iv + cipher(Cipher.ENCRYPT_MODE, aesKey, iv).doFinal(plainText.toByteArray())

        return hmac(hmacKey, payload) + Base64.getEncoder().encodeToString(payload)
    }

    /** Returns null when the password is wrong or the data is damaged. */
    fun decrypt(password: String, encrypted: String): String? {
        if (encrypted.length <= HMAC_HEX_CHARS) return null

        return try {
            val payload = Base64.getDecoder().decode(encrypted.substring(HMAC_HEX_CHARS))
            val iv = payload.copyOfRange(0, IV_BYTES)
            val (aesKey, hmacKey) = deriveKeys(password, iv)
            val expected = hmac(hmacKey, payload).toByteArray()

            if (!MessageDigest.isEqual(expected, encrypted.substring(0, HMAC_HEX_CHARS).toByteArray())) {
                null
            } else {
                String(cipher(Cipher.DECRYPT_MODE, aesKey, iv).doFinal(payload, IV_BYTES, payload.size - IV_BYTES))
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun deriveKeys(password: String, salt: ByteArray): Pair<ByteArray, ByteArray> {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BYTES * 2 * 8)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded

        return key.copyOfRange(0, KEY_BYTES) to key.copyOfRange(KEY_BYTES, KEY_BYTES * 2)
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray) =
        Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        }

    private fun hmac(key: ByteArray, payload: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
        mac.update("aes".toByteArray())

        return mac.doFinal(payload).joinToString("") { "%02x".format(it) }
    }
}
