package io.github.ownpass.android.session

import io.github.ownpass.android.crypto.Aad
import io.github.ownpass.android.crypto.Kdf
import io.github.ownpass.android.crypto.deriveRoot
import io.github.ownpass.android.crypto.encrypt
import io.github.ownpass.android.crypto.toB64u
import io.github.ownpass.android.crypto.x25519PublicKey
import io.github.ownpass.android.ok
import org.json.JSONObject

/** An account as a server would hold it, with the cheapest settings that are allowed. */
object Fixtures {
    const val PASSWORD = "correct horse"
    const val ID = "0190b5a0-0000-7000-8000-000000000001"

    private val kdf = Kdf(1, "argon2id", 19456, 2, 1, "000102030405060708090a0b0c0d0e0f")
    private val kek = deriveRoot(PASSWORD, kdf).kek
    val vaultKey = ByteArray(32) { 1 }
    private val secretKey = ByteArray(32) { 2 }
    val publicKey = x25519PublicKey(secretKey).toB64u()

    private fun kdfJson() = JSONObject()
        .put("version", kdf.version).put("algorithm", kdf.algorithm).put("memoryKiB", kdf.memoryKiB)
        .put("iterations", kdf.iterations).put("parallelism", kdf.parallelism).put("salt", kdf.salt)

    private fun keys() = JSONObject()
        .put("accountId", ID)
        .put("kdf", kdfJson())
        .put("protectedVaultKey", encrypt(kek, vaultKey, Aad.vaultKey(ID)))
        .put("publicKey", publicKey)
        .put("encryptedPrivateKey", encrypt(vaultKey, secretKey, Aad.privateKey(ID)))

    fun prelogin() = ok(JSONObject().put("kdf", kdfJson()).toString())

    fun keysAnswer() = ok(keys().toString())

    fun pending(status: String) = ok("""{"status":"$status","pendingToken":"pending-token"}""")

    fun authenticated(shownPublicKey: String = publicKey) = ok(
        JSONObject()
            .put("status", "authenticated")
            .put("session", JSONObject().put("accessToken", "access").put("refreshToken", "refresh"))
            .put(
                "account",
                JSONObject().put("id", ID).put("name", "Ann").put("email", "ann@example.com").put("role", "user")
                    .put("mfaEnabled", false).put("publicKey", shownPublicKey),
            )
            .put("keys", keys())
            .toString(),
    )

    fun registered() = ok("""{"device":{"id":"device-1"},"deviceToken":"device-token"}""")
}

class MemoryDeviceStore(private var known: KnownDevice? = null) : DeviceStore {
    private var last: LastLogin? = null

    override fun device(server: String, email: String) = known

    override fun saveDevice(server: String, email: String, device: KnownDevice) {
        known = device
    }

    override fun lastLogin() = last

    override fun saveLastLogin(login: LastLogin) {
        last = login
    }
}
