package io.github.ownpass.android.vault

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.api.ApiException
import io.github.ownpass.android.crypto.Aad
import io.github.ownpass.android.crypto.decrypt
import io.github.ownpass.android.crypto.encrypt
import io.github.ownpass.android.crypto.hkdf
import io.github.ownpass.android.crypto.padPayload
import io.github.ownpass.android.session.Unlocked
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** [parent] is null at the top. */
data class Folder(val id: String, val name: String, val parent: String?, val depth: Int = 0)

const val MAX_FOLDER_NAME = 100

private const val ATTEMPTS = 3
private const val PATH = "/v1/account/folders"

/**
 * The folders of the signed in account and which record is in which (crypto-spec 7.11). They are private to it, also
 * for shared records. Calls that reach the network block; reading never waits for them.
 */
class Folders(private val api: ApiClient, private val me: Unlocked) {
    /** False until loaded, and on a server that has no folders. */
    @Volatile
    var available = false
        private set

    /** Never changed in place, so reading needs no lock. Keys this app does not know stay as they are. */
    @Volatile
    private var doc = empty()
    private var revision = 0

    @Synchronized
    fun load() {
        val stored = try {
            api.json("GET", PATH)
        } catch (e: ApiException) {
            if (e.status != 404) throw e
            available = false

            return
        }
        // An older one than seen before is a server going back in time.
        val number = stored.getInt("revision")
        if (number >= revision) {
            doc = if (stored.isNull("data")) empty() else parse(String(decrypt(key(), stored.getString("data"), Aad.folders(me.account.id))))
            revision = number
        }
        available = true
    }

    /** The folders inside one folder, or at the top, by name. */
    fun children(parent: String?): List<Folder> = children(doc, parent)

    /** Every folder, each followed by what is inside it. */
    fun tree(): List<Folder> {
        val current = doc
        fun walk(parent: String?, depth: Int): List<Folder> =
            children(current, parent).flatMap { listOf(it.copy(depth = depth)) + walk(it.id, depth + 1) }

        return walk(null, 0)
    }

    fun get(id: String): Folder? {
        val current = doc

        return all(current).firstOrNull { it.id == id }?.copy(parent = parentIn(current, id))
    }

    /** The folders from the top down to this one. */
    fun path(id: String?): List<Folder> {
        val folder = id?.let(::get) ?: return emptyList()

        return path(folder.parent) + folder
    }

    /** The folder a record is in, null for none. */
    fun folderOf(recordId: String): String? {
        val current = doc
        val id = current.getJSONObject("items").optString(recordId)

        return id.takeIf { wanted -> all(current).any { it.id == wanted } }
    }

    fun create(name: String, parent: String?): String {
        val id = UUID.randomUUID().toString()
        val clean = cleanName(name)
        change { it.getJSONArray("folders").put(JSONObject().put("id", id).put("name", clean).put("parent", parent ?: JSONObject.NULL)) }

        return id
    }

    /** Renames a folder, moves it, or both. */
    fun update(id: String, name: String, parent: String?) {
        val clean = cleanName(name)
        change { next ->
            val folder = objects(next).firstOrNull { it.getString("id") == id } ?: error("That folder is gone.")
            var above = parent
            while (above != null) {
                require(above != id) { "A folder cannot be moved into itself." }
                above = parentIn(next, above)
            }
            folder.put("name", clean).put("parent", parent ?: JSONObject.NULL)
        }
    }

    /** Deletes a folder. What was in it moves up one level. */
    fun remove(id: String) = change { next ->
        if (all(next).none { it.id == id }) return@change
        val up = parentIn(next, id)
        val kept = JSONArray()
        objects(next).filter { it.getString("id") != id }.forEach { folder ->
            if (parentOf(folder) == id) folder.put("parent", up ?: JSONObject.NULL)
            kept.put(folder)
        }
        next.put("folders", kept)
        val items = next.getJSONObject("items")
        items.keys().asSequence().toList().filter { items.getString(it) == id }.forEach {
            if (up == null) items.remove(it) else items.put(it, up)
        }
    }

    /** Puts a record in a folder, or in none with null. */
    fun place(recordId: String, folder: String?) = change { next ->
        val items = next.getJSONObject("items")
        if (folder == null) {
            items.remove(recordId)
        } else {
            require(all(next).any { it.id == folder }) { "That folder is gone." }
            items.put(recordId, folder)
        }
    }

    /**
     * Applies a change and stores the result. When another device wrote first, its document is read and the change is
     * made again on top of it.
     */
    @Synchronized
    private fun change(apply: (JSONObject) -> Unit) {
        if (!available) load()
        check(available) { "This server has no folders yet." }
        var attempt = 1
        while (true) {
            val next = JSONObject(doc.toString())
            apply(next)
            val data = encrypt(key(), padPayload(next.toString()), Aad.folders(me.account.id))
            try {
                val stored = api.json("PUT", PATH, JSONObject().put("data", data).put("expectedRevision", revision))
                doc = next
                revision = stored.getInt("revision")

                return
            } catch (e: ApiException) {
                if (e.status == 413) error("There are too many folders and filed items to store.")
                if (e.status != 412) throw e
                if (attempt++ >= ATTEMPTS) error("The folders keep changing elsewhere. Try again.")
                load()
            }
        }
    }

    // From the account key and not the vault key, so that rotating the vault key leaves it readable.
    private fun key() = hkdf(me.secretKey, "ownpass/v1/folders")

    private fun empty() = JSONObject().put("v", 1).put("folders", JSONArray()).put("items", JSONObject())

    private fun parse(json: String): JSONObject {
        val value = JSONObject(json)
        require(value.opt("v") == 1) { "The folders were written by a newer version of OwnPass." }
        require(value.opt("folders") is JSONArray && value.opt("items") is JSONObject) { "The folders are damaged." }
        require(objects(value).all { it.opt("id") is String && it.opt("name") is String }) { "The folders are damaged." }

        return value
    }

    private fun objects(doc: JSONObject): List<JSONObject> {
        val folders = doc.getJSONArray("folders")

        return List(folders.length()) { folders.getJSONObject(it) }
    }

    private fun parentOf(folder: JSONObject): String? = if (folder.isNull("parent")) null else folder.getString("parent")

    private fun all(doc: JSONObject) = objects(doc).map { Folder(it.getString("id"), it.getString("name"), parentOf(it)) }

    /** The parent a folder is shown under. One that is missing, or leads in a circle, puts the folder at the top. */
    private fun parentIn(doc: JSONObject, id: String): String? {
        val byId = all(doc).associateBy { it.id }
        val parent = byId[id]?.parent
        val seen = mutableSetOf(id)
        var next = parent
        while (next != null) {
            if (!seen.add(next) || next !in byId) return null
            next = byId[next]?.parent
        }

        return parent
    }

    private fun children(doc: JSONObject, parent: String?) =
        all(doc).filter { parentIn(doc, it.id) == parent }.map { it.copy(parent = parent) }.sortedBy { it.name.lowercase() }

    private fun cleanName(name: String): String {
        val clean = name.trim().take(MAX_FOLDER_NAME)
        require(clean.isNotEmpty()) { "A folder needs a name." }

        return clean
    }
}
