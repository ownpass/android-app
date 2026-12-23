package io.github.ownpass.android.crypto

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The key derivation settings the server keeps for an account (crypto-spec 5.1). */
data class Kdf(
    val version: Int,
    val algorithm: String,
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
    val salt: String,
) {
    /** A server cannot make a client derive with weaker or absurd settings. */
    fun requireAllowed() {
        require(
            version == 1 && algorithm == "argon2id" &&
                memoryKiB in 19456..262144 && iterations in 2..10 && parallelism == 1 &&
                salt.matches(Regex("[0-9a-f]{32}")),
        ) { "The server sent key derivation settings that are not allowed." }
    }
}

private val random = SecureRandom()

fun randomBytes(count: Int): ByteArray = ByteArray(count).also(random::nextBytes)

/** Argon2id of the NFKC-normalized password, 32 bytes. */
fun argon2id(password: String, kdf: Kdf): ByteArray {
    kdf.requireAllowed()
    val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
        .withVersion(Argon2Parameters.ARGON2_VERSION_13)
        .withSalt(fromHex(kdf.salt))
        .withMemoryAsKB(kdf.memoryKiB)
        .withIterations(kdf.iterations)
        .withParallelism(kdf.parallelism)
        .build()
    val generator = Argon2BytesGenerator().apply { init(parameters) }
    val bytes = Normalizer.normalize(password, Normalizer.Form.NFKC).toByteArray()

    return ByteArray(32).also { generator.generateBytes(bytes, it) }.also { bytes.fill(0) }
}

/** HKDF-SHA256 with an empty salt, 32 bytes out. */
fun hkdf(input: ByteArray, info: String): ByteArray {
    val generator = HKDFBytesGenerator(SHA256Digest()).apply { init(HKDFParameters(input, null, info.toByteArray())) }

    return ByteArray(32).also { generator.generateBytes(it, 0, it.size) }
}

fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

private fun gcm(mode: Int, key: ByteArray, nonce: ByteArray, aad: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
    init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
    updateAAD(aad.toByteArray())
}

/** Enc of crypto-spec 6.2. The nonce is only given by the tests. */
fun encrypt(key: ByteArray, plain: ByteArray, aad: String, nonce: ByteArray = randomBytes(12)): String =
    "1.${nonce.toB64u()}.${gcm(Cipher.ENCRYPT_MODE, key, nonce, aad).doFinal(plain).toB64u()}"

/** Dec of crypto-spec 6.2. Throws on an unknown suite or when the tag does not verify. */
fun decrypt(key: ByteArray, encrypted: String, aad: String): ByteArray {
    val parts = encrypted.split('.')
    require(parts.size == 3 && parts[0] == "1") { "Unsupported encrypted value" }

    return gcm(Cipher.DECRYPT_MODE, key, fromB64u(parts[1]), aad).doFinal(fromB64u(parts[2]))
}

fun x25519PublicKey(secretKey: ByteArray): ByteArray = X25519PrivateKeyParameters(secretKey, 0).generatePublicKey().encoded

/** Throws for a low-order public key, whose shared secret would be all zero (crypto-spec 7.8.2). */
fun x25519(secretKey: ByteArray, publicKey: ByteArray): ByteArray = ByteArray(32).also {
    X25519PrivateKeyParameters(secretKey, 0).generateSecret(X25519PublicKeyParameters(publicKey, 0), it, 0)
}
