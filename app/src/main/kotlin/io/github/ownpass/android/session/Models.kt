package io.github.ownpass.android.session

import io.github.ownpass.android.crypto.Kdf
import org.json.JSONObject

data class Account(
    val id: String,
    val name: String,
    val email: String,
    val role: String,
    val mfaEnabled: Boolean,
    val publicKey: String,
) {
    companion object {
        fun from(json: JSONObject) = Account(
            id = json.getString("id"),
            name = json.getString("name"),
            email = json.getString("email"),
            role = json.getString("role"),
            mfaEnabled = json.getBoolean("mfaEnabled"),
            publicKey = json.getString("publicKey"),
        )
    }
}

/** The wrapped key material of an account (docs/openapi.yaml, AccountKeys). */
data class AccountKeys(
    val accountId: String,
    val kdf: Kdf,
    val protectedVaultKey: String,
    val encryptedPrivateKey: String,
) {
    companion object {
        fun from(json: JSONObject) = AccountKeys(
            accountId = json.getString("accountId"),
            kdf = kdfFrom(json.getJSONObject("kdf")),
            protectedVaultKey = json.getString("protectedVaultKey"),
            encryptedPrivateKey = json.getString("encryptedPrivateKey"),
        )
    }
}

/**
 * Reads the settings strictly: a missing or odd value becomes one that [Kdf.requireAllowed] refuses, or a parse error.
 */
fun kdfFrom(json: JSONObject) = Kdf(
    version = json.getInt("version"),
    algorithm = json.getString("algorithm"),
    memoryKiB = json.getInt("memoryKiB"),
    iterations = json.getInt("iterations"),
    parallelism = json.getInt("parallelism"),
    salt = json.getString("salt"),
)
