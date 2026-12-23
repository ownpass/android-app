package io.github.ownpass.android.vault

import org.json.JSONObject

enum class Access { OWNER, EDIT, VIEW }

fun accessFrom(value: String) = when (value) {
    "owner" -> Access.OWNER
    "edit" -> Access.EDIT
    "view" -> Access.VIEW
    else -> throw IllegalArgumentException("Unknown access level")
}

val Access.wire get() = name.lowercase()

data class Share(val recipientId: String, val access: Access) {
    companion object {
        fun from(json: JSONObject) = Share(json.getString("recipientId"), accessFrom(json.getString("access")))
    }
}

/** A decrypted record. It only ever exists in memory while the vault is unlocked. */
class Item(
    val id: String,
    val ownerId: String,
    val revision: Int,
    val access: Access,
    val type: String,
    val name: String,
    val fields: Map<String, String>,
    val shares: List<Share>,
    val createdAt: String,
    val updatedAt: String,
    internal val itemKey: ByteArray,
    /** The whole decrypted payload, so that keys this app does not know survive a rewrite (crypto-spec 7.2). */
    internal val payload: JSONObject,
) {
    fun withShares(shares: List<Share>) =
        Item(id, ownerId, revision, access, type, name, fields, shares, createdAt, updatedAt, itemKey, payload)

    override fun toString() = "Item($id)"
}
