package io.github.ownpass.android.vault

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.api.ApiException
import io.github.ownpass.android.crypto.Aad
import io.github.ownpass.android.crypto.decrypt
import io.github.ownpass.android.crypto.encrypt
import io.github.ownpass.android.crypto.fromB64u
import io.github.ownpass.android.crypto.padPayload
import io.github.ownpass.android.crypto.randomBytes
import io.github.ownpass.android.crypto.unwrapShare
import io.github.ownpass.android.crypto.uuidv7
import io.github.ownpass.android.session.Unlocked
import org.json.JSONArray
import org.json.JSONObject

data class SyncReport(
    /** Things that look like a misbehaving server. The person is told, and nothing is overwritten. */
    val warnings: List<String>,
    /** Ids of records that could not be decrypted. */
    val unreadable: List<String>,
)

/** [conflictCopy] is set when someone else changed the record first: the edit was kept as that new item. */
data class SaveResult(val item: Item, val conflictCopy: Item? = null)

/** A share with the item key wrapped for its recipient, ready to upload. */
data class WrappedShare(val recipientId: String, val access: Access, val key: String)

data class ChangedKey(val pinned: String, val offered: String)

/**
 * The decrypted records of one unlocked session, and everything that changes them. Drop it when the session locks.
 * Calls that reach the network block, so run them off the main thread. Reading [items] never waits for them.
 */
class Vault(
    private val api: ApiClient,
    private val me: Unlocked,
    private val seenStore: SeenStore,
    val pins: Pins,
) {
    @Volatile
    var items: Map<String, Item> = emptyMap()
        private set

    @Volatile
    var types: List<ItemType> = builtinTypes
        private set

    /** Owners whose key changed since it was pinned. Their items are not shown until the person decides. */
    @Volatile
    var blocked: Map<String, ChangedKey> = emptyMap()
        private set

    val accountId get() = me.account.id

    private var cursor: String? = null
    private val seen = seenStore.load().toMutableMap()

    fun loadTypes() {
        types = mergeTypes(JSONArray(api.send("GET", "/v1/item-types")))
    }

    /** Brings the records up to date with the change feed, or does a full sync when there is no cursor yet. */
    @Synchronized
    fun sync(): SyncReport {
        val warnings = mutableListOf<String>()
        val unreadable = mutableListOf<String>()
        try {
            try {
                pull(warnings, unreadable)
            } catch (e: ApiException) {
                if (e.status != 410) throw e
                // The server forgot the position we kept: read everything again instead of trusting our copy.
                cursor = null
                pull(warnings, unreadable)
            }
        } finally {
            seenStore.save(seen.toMap())
        }

        return SyncReport(warnings, unreadable)
    }

    /** After the person accepted a changed key: read everything again, now with the new pin. */
    @Synchronized
    fun resync(): SyncReport {
        cursor = null
        blocked = emptyMap()

        return sync()
    }

    private fun pull(warnings: MutableList<String>, unreadable: MutableList<String>) {
        val full = cursor == null
        val present = mutableSetOf<String>()
        var next = cursor
        do {
            val query = buildMap {
                put("limit", "200")
                next?.let { put("since", it) }
            }
            val page = api.json("GET", "/v1/records", query = query)
            val records = page.getJSONArray("records")
            for (i in 0 until records.length()) {
                val record = records.getJSONObject(i)
                present += record.getString("id")
                apply(record, warnings, unreadable)
            }
            next = page.getString("cursor")
        } while (page.getBoolean("hasMore"))

        if (full) {
            val dropped = items.values.filter { it.id !in present }
            // A shared record may leave the list when the share ends. One of ours may not just disappear.
            dropped.filter { it.access == Access.OWNER && seen[it.id]?.deleted == false }
                .forEach { warnings += "The server dropped \"${it.name}\" without telling you it was deleted." }
            items = items - dropped.map { it.id }.toSet()
        }
        cursor = next
    }

    private fun apply(record: JSONObject, warnings: MutableList<String>, unreadable: MutableList<String>) {
        val id = record.getString("id")
        val revision = record.getInt("revision")
        val before = seen[id]
        if (!record.isNull("deletedAt")) {
            items = items - id
            // Only our own delete is for good. A share that ended can be given again (crypto-spec 7.8.5).
            val gone = before?.deleted == true || record.getString("ownerId") == accountId
            seen[id] = Seen(maxOf(revision, before?.revision ?: 0), gone)

            return
        }
        if (before?.deleted == true) {
            warnings += "The server sent back a record that was deleted. It was ignored."

            return
        }
        if (before != null && revision < before.revision) {
            warnings += "The server sent an older version of a record than this device saw before. It was ignored."

            return
        }
        try {
            store(open(record))
        } catch (e: PinChangedException) {
            blocked = blocked + (e.accountId to ChangedKey(e.pinned, e.offered))
            items = items.filterValues { it.ownerId != e.accountId }
        } catch (e: Exception) {
            unreadable += id
        }
    }

    /** Decrypts one record: the item key from the vault key (ours) or from the share key (shared with us). */
    private fun open(record: JSONObject): Item {
        require(!record.isNull("key") && !record.isNull("data")) { "A record without content" }
        val id = record.getString("id")
        val ownerId = record.getString("ownerId")
        val key = record.getString("key")
        val itemKey = if (record.getString("keyType") == "share") {
            val ownerPublicKey = record.getString("ownerPublicKey")
            pins.check(ownerId, ownerPublicKey)
            unwrapShare(key, ownerId, fromB64u(ownerPublicKey), accountId, me.secretKey, id)
        } else {
            decrypt(me.vaultKey, key, Aad.itemKey(ownerId, id))
        }
        val payload = JSONObject(String(decrypt(itemKey, record.getString("data"), Aad.itemData(ownerId, id))))
        require(payload.opt("v") == 1) { "This record was written by a newer version of OwnPass." }
        val fields = payload.getJSONObject("fields")
        val shares = record.optJSONArray("shares")

        return Item(
            id = id,
            ownerId = ownerId,
            revision = record.getInt("revision"),
            access = accessFrom(record.getString("access")),
            type = payload.opt("type") as? String ?: throw IllegalArgumentException("Damaged record"),
            name = payload.opt("name") as? String ?: throw IllegalArgumentException("Damaged record"),
            fields = fields.keys().asSequence()
                .mapNotNull { name -> (fields.opt(name) as? String)?.let { name to it } }
                .toMap(),
            shares = List(shares?.length() ?: 0) { Share.from(shares!!.getJSONObject(it)) },
            createdAt = record.getString("createdAt"),
            updatedAt = record.getString("updatedAt"),
            itemKey = itemKey,
            payload = payload,
        )
    }

    @Synchronized
    fun create(type: String, name: String, fields: Map<String, String>): Item {
        val payload = JSONObject().put("v", 1).put("type", type).put("name", name)
            .put("fields", JSONObject(fields.filterValues { it.isNotEmpty() }))

        return createFrom(payload)
    }

    private fun createFrom(payload: JSONObject): Item {
        val id = uuidv7()
        val itemKey = randomBytes(32)
        val body = JSONObject()
            .put("id", id)
            .put("key", encrypt(me.vaultKey, itemKey, Aad.itemKey(accountId, id)))
            .put("data", seal(itemKey, accountId, id, payload))
        val item = open(api.json("POST", "/v1/records", body))

        return keep(item)
    }

    /**
     * Saves an edit of [item] as it was when the person started editing. An empty value removes a field. When the record
     * changed since, nothing is overwritten: if the contents differ, our version is kept as a new item named
     * "(conflict)" and the server's version stays (crypto-spec 7.6).
     */
    @Synchronized
    fun update(item: Item, name: String, fields: Map<String, String>): SaveResult {
        val payload = rewrite(item, name, fields)
        val body = JSONObject().put("data", seal(item.itemKey, item.ownerId, item.id, payload))
        try {
            val record = api.json("PUT", "/v1/records/${item.id}", body, headers = ifMatch(item))

            return SaveResult(keep(open(record)))
        } catch (e: ApiException) {
            if (e.status != 412) throw e
        }

        val latest = keep(open(api.json("GET", "/v1/records/${item.id}")))
        if (latest.name == name && sameFields(latest.payload, payload)) return SaveResult(latest)

        // The groups of an item are sealed to its record id (crypto-spec 7.9), so a copy starts without them.
        payload.remove("sharing")

        return SaveResult(latest, createFrom(payload.put("name", "$name (conflict)")))
    }

    /** Deletes one of our own records: the server keeps a tombstone so other devices learn of it. */
    @Synchronized
    fun delete(item: Item) {
        api.send("DELETE", "/v1/records/${item.id}", headers = ifMatch(item))
        forget(item.id, Seen(item.revision + 1, deleted = true))
    }

    /** Removes a record somebody shared with us from our own list. The owner keeps it. */
    @Synchronized
    fun leave(item: Item) {
        api.send("DELETE", "/v1/records/${item.id}/shares/$accountId")
        forget(item.id, Seen(item.revision, deleted = false))
    }

    /**
     * Replaces the item key (crypto-spec 7.8.5). [wrap] makes a share key for every recipient that stays. The server
     * deletes every other share in the same step, so a removed person cannot read later edits.
     */
    @Synchronized
    fun rotate(item: Item, wrap: (ByteArray) -> List<WrappedShare>): Item {
        val itemKey = randomBytes(32)
        val shares = JSONArray()
        wrap(itemKey).forEach {
            shares.put(JSONObject().put("recipientId", it.recipientId).put("access", it.access.wire).put("key", it.key))
        }
        val body = JSONObject()
            .put("key", encrypt(me.vaultKey, itemKey, Aad.itemKey(accountId, item.id)))
            .put("data", seal(itemKey, accountId, item.id, item.payload))
            .put("shares", shares)

        return keep(open(api.json("POST", "/v1/records/${item.id}/rotate", body, headers = ifMatch(item))))
    }

    /** Takes over the shares of an item after they changed on the server. */
    @Synchronized
    fun sharesChanged(id: String, change: (List<Share>) -> List<Share>): Item? {
        val item = items[id] ?: return null

        return item.withShares(change(item.shares)).also { items = items + (id to it) }
    }

    /** The payload of [item] with a new name and fields. What this app does not know stays as it is. */
    private fun rewrite(item: Item, name: String, edited: Map<String, String>): JSONObject {
        val payload = JSONObject(item.payload.toString())
        val fields = payload.getJSONObject("fields")
        edited.forEach { (field, value) -> if (value.isEmpty()) fields.remove(field) else fields.put(field, value) }

        return payload.put("name", name)
    }

    private fun sameFields(a: JSONObject, b: JSONObject): Boolean {
        val first = a.getJSONObject("fields")
        val second = b.getJSONObject("fields")
        val names = first.keys().asSequence().toSet() + second.keys().asSequence().toSet()

        return names.all { first.optString(it) == second.optString(it) }
    }

    private fun ifMatch(item: Item) = mapOf("If-Match" to "\"${item.revision}\"")

    private fun seal(itemKey: ByteArray, ownerId: String, id: String, payload: JSONObject) =
        encrypt(itemKey, padPayload(payload.toString()), Aad.itemData(ownerId, id))

    private fun store(item: Item) {
        // Sharing groups (crypto-spec 7.9) are records but not items. This app does not manage them yet.
        items = if (item.type == "@group") items - item.id else items + (item.id to item)
        seen[item.id] = Seen(item.revision, deleted = false)
    }

    private fun keep(item: Item): Item {
        store(item)
        seenStore.save(seen.toMap())

        return item
    }

    private fun forget(id: String, last: Seen) {
        items = items - id
        seen[id] = last
        seenStore.save(seen.toMap())
    }
}
