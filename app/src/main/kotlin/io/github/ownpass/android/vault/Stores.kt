package io.github.ownpass.android.vault

import android.content.Context
import org.json.JSONObject

/** What this device has seen of a record, to notice a server that goes back in time (crypto-spec 7.5). */
data class Seen(val revision: Int, val deleted: Boolean)

interface SeenStore {
    fun load(): Map<String, Seen>
    fun save(seen: Map<String, Seen>)
}

/** The public key first seen for an account. */
data class Pin(val publicKey: String, val verified: Boolean)

/** Pins live on this device only, never on the server (crypto-spec 7.8.6). */
interface PinStore {
    fun load(): Map<String, Pin>
    fun save(pins: Map<String, Pin>)
}

/** One JSON object per account in the private preferences of the app. It holds ids, revisions and public keys only. */
private class JsonPreference(context: Context, name: String, private val accountId: String) {
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun <T> load(read: (JSONObject) -> T): Map<String, T> {
        // Damaged content throws: starting empty would silently forget every pin.
        val json = JSONObject(preferences.getString(accountId, null) ?: return emptyMap())

        return json.keys().asSequence().associateWith { read(json.getJSONObject(it)) }
    }

    fun <T> save(values: Map<String, T>, write: (T) -> JSONObject) {
        val json = JSONObject()
        values.forEach { (key, value) -> json.put(key, write(value)) }
        preferences.edit().putString(accountId, json.toString()).apply()
    }
}

class PreferencesSeenStore(context: Context, accountId: String) : SeenStore {
    private val preference = JsonPreference(context, "seen", accountId)

    override fun load() = preference.load { Seen(it.getInt("revision"), it.getBoolean("deleted")) }

    override fun save(seen: Map<String, Seen>) =
        preference.save(seen) { JSONObject().put("revision", it.revision).put("deleted", it.deleted) }
}

class PreferencesPinStore(context: Context, accountId: String) : PinStore {
    private val preference = JsonPreference(context, "pins", accountId)

    override fun load() = preference.load { Pin(it.getString("publicKey"), it.getBoolean("verified")) }

    override fun save(pins: Map<String, Pin>) =
        preference.save(pins) { JSONObject().put("publicKey", it.publicKey).put("verified", it.verified) }
}
