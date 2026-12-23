package io.github.ownpass.android.crypto

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The vectors of docs/test-vectors, which the web client and the server are held to as well. */
class CryptoVectorsTest {
    private val vectors = JSONObject(File(System.getenv("VECTORS") ?: "/docs/test-vectors/crypto-v1.json").readText())
    private val input = vectors.getJSONObject("input")
    private val output = vectors.getJSONObject("output")

    private val accountId = input.getString("accountId")
    private val itemId = input.getString("itemId")
    private val recipientId = input.getJSONObject("recipient").getString("accountId")
    private val vaultKey = fromHex(input.getString("vaultKey"))
    private val itemKey = fromHex(input.getString("itemKey"))
    private val ownerSecret = fromHex(input.getString("accountSecretKey"))
    private val recipientSecret = fromHex(input.getJSONObject("recipient").getString("secretKey"))

    private fun nonce(name: String) = fromHex(input.getJSONObject("nonces").getString(name))

    @Test
    fun derivesTheAuthKeyAndTheKek() {
        val json = input.getJSONObject("kdf")
        val kdf = Kdf(
            json.getInt("version"), json.getString("algorithm"), json.getInt("memoryKiB"),
            json.getInt("iterations"), json.getInt("parallelism"), json.getString("salt"),
        )

        val keys = deriveRoot(input.getString("password"), kdf)

        assertEquals(output.getString("authKey"), keys.authKey.toHex())
        assertEquals(output.getString("kek"), keys.kek.toHex())
    }

    @Test
    fun wrapsTheVaultKeyTheItemKeyAndThePrivateKey() {
        val kek = fromHex(output.getString("kek"))

        val wrappedVault = encrypt(kek, vaultKey, Aad.vaultKey(accountId), nonce("protectedVaultKey"))
        val wrappedItem = encrypt(vaultKey, itemKey, Aad.itemKey(accountId, itemId), nonce("itemKey"))
        val wrappedPrivate = encrypt(vaultKey, ownerSecret, Aad.privateKey(accountId), nonce("accountPrivateKey"))

        assertEquals(output.getString("protectedVaultKey"), wrappedVault)
        assertEquals(output.getString("itemKey"), wrappedItem)
        assertEquals(output.getString("encryptedPrivateKey"), wrappedPrivate)
    }

    @Test
    fun padsAndEncryptsThePayload() {
        val padded = padPayload(input.getString("payload"))

        val sealed = encrypt(itemKey, padded, Aad.itemData(accountId, itemId), nonce("itemData"))
        val opened = decrypt(itemKey, sealed, Aad.itemData(accountId, itemId))

        assertEquals(output.getInt("paddedPayloadBytes"), padded.size)
        assertEquals(output.getString("itemData"), sealed)
        assertEquals("Example", JSONObject(String(opened)).getString("name"))
    }

    @Test
    fun derivesThePublicKeyAndTheFingerprint() {
        val publicKey = x25519PublicKey(ownerSecret)

        val print = fingerprint(publicKey)

        assertEquals(output.getString("accountPublicKey"), publicKey.toB64u())
        assertEquals(output.getString("accountFingerprint"), print)
    }

    @Test
    fun wrapsAShareKeyThatTheRecipientOpens() {
        val recipientPublic = x25519PublicKey(recipientSecret)

        val wrapped = wrapForRecipient(itemKey, accountId, ownerSecret, recipientId, recipientPublic, itemId, nonce("shareKey"))
        val opened = unwrapShare(wrapped, accountId, x25519PublicKey(ownerSecret), recipientId, recipientSecret, itemId)

        assertEquals(output.getString("shareKey"), wrapped)
        assertEquals(input.getString("itemKey"), opened.toHex())
    }
}
