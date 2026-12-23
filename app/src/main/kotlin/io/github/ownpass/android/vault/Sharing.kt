package io.github.ownpass.android.vault

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.crypto.fromB64u
import io.github.ownpass.android.crypto.wrapForRecipient
import io.github.ownpass.android.session.Unlocked
import org.json.JSONObject

data class DirectoryEntry(val id: String, val name: String, val email: String, val publicKey: String)

/** Someone on the server, with what this device knows about their key. */
data class Person(val entry: DirectoryEntry, val fingerprint: String, val state: PinState)

/** Everything the owner of a record does with other accounts: find them, check their keys, share, change, revoke. */
class Sharing(private val api: ApiClient, private val vault: Vault, private val me: Unlocked) {
    @Volatile
    private var directory: Map<String, DirectoryEntry> = emptyMap()

    /** All active accounts. A self-hosted server is small, and the app needs every key to rotate a record. */
    fun loadDirectory() {
        val all = mutableMapOf<String, DirectoryEntry>()
        var cursor: String? = null
        do {
            val query = buildMap {
                put("limit", "100")
                cursor?.let { put("cursor", it) }
            }
            val page = api.json("GET", "/v1/directory", query = query)
            val items = page.getJSONArray("items")
            for (i in 0 until items.length()) {
                val json = items.getJSONObject(i)
                val entry = DirectoryEntry(
                    json.getString("id"), json.getString("name"), json.getString("email"), json.getString("publicKey"),
                )
                all[entry.id] = entry
            }
            cursor = if (page.isNull("nextCursor")) null else page.getString("nextCursor")
        } while (cursor != null)
        directory = all
    }

    /** Null when the account is not in the directory (deactivated, for one). */
    fun nameOf(accountId: String): String? = directory[accountId]?.name

    /** Accounts other than our own that match a name or address. */
    fun search(query: String): List<Person> {
        val needle = query.trim().lowercase()

        return directory.values
            .filter { it.id != vault.accountId && needle in "${it.name} ${it.email}".lowercase() }
            .sortedBy { it.name.lowercase() }
            .map(::person)
    }

    /** Everyone an item is shared with that the directory knows. */
    fun recipients(item: Item): List<Pair<Person, Access>> =
        item.shares.mapNotNull { share -> directory[share.recipientId]?.let { person(it) to share.access } }

    fun share(item: Item, accountId: String, access: Access) {
        require(item.ownerId == vault.accountId) { "Only the owner can share an item." }
        require(access != Access.OWNER)
        val entry = trusted(accountId)
        val body = JSONObject()
            .put("recipientId", accountId)
            .put("access", access.wire)
            .put("key", wrap(item.id, entry, item.itemKey))
        val share = Share.from(api.json("POST", "/v1/records/${item.id}/shares", body))
        vault.sharesChanged(item.id) { shares -> shares.filter { it.recipientId != accountId } + share }
    }

    fun setAccess(item: Item, accountId: String, access: Access) {
        require(access != Access.OWNER)
        val body = JSONObject().put("access", access.wire)
        val share = Share.from(api.json("PATCH", "/v1/records/${item.id}/shares/$accountId", body))
        vault.sharesChanged(item.id) { shares -> shares.map { if (it.recipientId == accountId) share else it } }
    }

    /**
     * Stops sharing with some people. The item key is replaced and everyone who stays gets the new one, so the people
     * removed cannot read later edits. They may have kept a copy of what they already saw.
     */
    fun revoke(item: Item, accountIds: Set<String>): Item {
        val staying = item.shares.filter { it.recipientId !in accountIds }

        return vault.rotate(item) { itemKey ->
            // All keys are checked before any is used.
            staying.map { it to trusted(it.recipientId) }
                .map { (share, entry) -> WrappedShare(share.recipientId, share.access, wrap(item.id, entry, itemKey)) }
        }
    }

    private fun person(entry: DirectoryEntry) =
        Person(entry, fingerprintOf(entry.publicKey), vault.pins.state(entry.id, entry.publicKey))

    /** Refuses a key that differs from the pin, and pins one that is new (trust on first use). */
    private fun trusted(accountId: String): DirectoryEntry {
        val entry = checkNotNull(directory[accountId]) { "This account is not on the server any more." }
        vault.pins.check(entry.id, entry.publicKey)

        return entry
    }

    private fun wrap(recordId: String, entry: DirectoryEntry, itemKey: ByteArray) = wrapForRecipient(
        itemKey, vault.accountId, me.secretKey, entry.id, fromB64u(entry.publicKey), recordId,
    )
}
