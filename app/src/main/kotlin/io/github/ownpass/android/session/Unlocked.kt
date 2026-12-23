package io.github.ownpass.android.session

import io.github.ownpass.android.crypto.Aad
import io.github.ownpass.android.crypto.decrypt
import io.github.ownpass.android.crypto.toB64u
import io.github.ownpass.android.crypto.x25519PublicKey
import java.security.GeneralSecurityException

/**
 * What an unlocked session holds. It only ever lives in memory. Locking drops the reference and does not overwrite the
 * keys: a call that is still encrypting with them would otherwise write data under a key of zeros.
 */
class Unlocked(val account: Account, val vaultKey: ByteArray, val secretKey: ByteArray)

class WrongPasswordException : Exception("That password is not right.")

/**
 * Unwraps the vault key and the private key with the key encryption key. The public key the server shows must belong
 * to the private key we just unwrapped, or the server is lying about who this account is.
 */
fun openKeys(kek: ByteArray, keys: AccountKeys, account: Account): Unlocked {
    check(keys.accountId == account.id) { "The server sent the keys of another account." }
    val vaultKey = try {
        decrypt(kek, keys.protectedVaultKey, Aad.vaultKey(keys.accountId))
    } catch (e: GeneralSecurityException) {
        throw WrongPasswordException()
    }

    return openWithVaultKey(vaultKey, keys, account)
}

/** The second half of [openKeys], for a vault key that biometrics gave back. */
fun openWithVaultKey(vaultKey: ByteArray, keys: AccountKeys, account: Account): Unlocked {
    check(keys.accountId == account.id) { "The server sent the keys of another account." }
    val secretKey = decrypt(vaultKey, keys.encryptedPrivateKey, Aad.privateKey(keys.accountId))
    check(x25519PublicKey(secretKey).toB64u() == account.publicKey) {
        "The server sent a public key that does not match your private key."
    }

    return Unlocked(account, vaultKey, secretKey)
}
