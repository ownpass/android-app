package io.github.ownpass.android.crypto

/** The two keys that come out of a master password (crypto-spec 5.2). */
class RootKeys(val authKey: ByteArray, val kek: ByteArray)

fun deriveRoot(password: String, kdf: Kdf): RootKeys {
    val root = argon2id(password, kdf)

    return RootKeys(hkdf(root, "ownpass/v1/auth"), hkdf(root, "ownpass/v1/kek")).also { root.fill(0) }
}

/** Associated data: what each ciphertext is bound to (crypto-spec 6.3). */
object Aad {
    fun vaultKey(accountId: String) = "ownpass/v1/vault-key:$accountId"
    fun folders(accountId: String) = "ownpass/v1/folders:$accountId"
    fun privateKey(accountId: String) = "ownpass/v1/account-private-key:$accountId"
    fun itemKey(ownerId: String, recordId: String) = "ownpass/v1/item-key:$ownerId:$recordId"
    fun itemData(ownerId: String, recordId: String) = "ownpass/v1/item-data:$ownerId:$recordId"
    fun shareKey(ownerId: String, recipientId: String, recordId: String) = "ownpass/v1/share-key:$ownerId:$recipientId:$recordId"
}

/** A UUIDv7: a millisecond timestamp followed by random bits. */
fun uuidv7(now: Long = System.currentTimeMillis()): String {
    val bytes = randomBytes(16)
    for (i in 0 until 6) bytes[i] = (now shr (8 * (5 - i))).toByte()
    bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x70).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
    val hex = bytes.toHex()

    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
}

/** Eight groups of four hex digits that people compare out of band. */
fun fingerprint(publicKey: ByteArray): String =
    sha256("ownpass/v1/fingerprint".toByteArray() + publicKey).copyOf(16).toHex().chunked(4).joinToString("-")

private fun shareWrapKey(
    shared: ByteArray,
    ownerId: String,
    recipientId: String,
    recordId: String,
    ownerPublic: ByteArray,
    recipientPublic: ByteArray,
) = hkdf(shared, "ownpass/v1/share:$ownerId:$recipientId:$recordId:${ownerPublic.toHex()}:${recipientPublic.toHex()}")

/** The owner wraps an item key for a recipient (crypto-spec 7.8.2). */
fun wrapForRecipient(
    itemKey: ByteArray,
    ownerId: String,
    ownerSecret: ByteArray,
    recipientId: String,
    recipientPublic: ByteArray,
    recordId: String,
    nonce: ByteArray = randomBytes(12),
): String {
    val wrap = shareWrapKey(
        x25519(ownerSecret, recipientPublic), ownerId, recipientId, recordId, x25519PublicKey(ownerSecret), recipientPublic,
    )

    return encrypt(wrap, itemKey, Aad.shareKey(ownerId, recipientId, recordId), nonce)
}

/** The recipient unwraps the share key the owner made. */
fun unwrapShare(
    shareKey: String,
    ownerId: String,
    ownerPublic: ByteArray,
    recipientId: String,
    recipientSecret: ByteArray,
    recordId: String,
): ByteArray {
    val wrap = shareWrapKey(
        x25519(recipientSecret, ownerPublic), ownerId, recipientId, recordId, ownerPublic, x25519PublicKey(recipientSecret),
    )

    return decrypt(wrap, shareKey, Aad.shareKey(ownerId, recipientId, recordId))
}

/** A payload is padded with spaces to a multiple of 256 bytes (crypto-spec 7.2). */
fun padPayload(json: String): ByteArray {
    val bytes = json.toByteArray()
    val size = maxOf(256, (bytes.size + 255) / 256 * 256)

    return ByteArray(size) { if (it < bytes.size) bytes[it] else ' '.code.toByte() }
}
