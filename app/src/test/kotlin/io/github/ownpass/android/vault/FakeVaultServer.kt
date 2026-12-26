package io.github.ownpass.android.vault

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.api.HttpRequest
import io.github.ownpass.android.api.HttpResponse
import io.github.ownpass.android.api.HttpTransport
import io.github.ownpass.android.crypto.toB64u
import io.github.ownpass.android.crypto.x25519PublicKey
import io.github.ownpass.android.session.Account
import io.github.ownpass.android.session.Unlocked
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

class MemorySeenStore(private var data: Map<String, Seen> = emptyMap()) : SeenStore {
    override fun load() = data
    override fun save(seen: Map<String, Seen>) { data = seen }
}

class MemoryPinStore : PinStore {
    private var data = emptyMap<String, Pin>()
    override fun load() = data
    override fun save(pins: Map<String, Pin>) { data = pins }
}

fun user(number: Int): Unlocked {
    val secret = ByteArray(32) { number.toByte() }
    val account = Account(
        "0190b5a0-0000-7000-8000-00000000000$number", "User $number", "u$number@example.com", "user", false,
        x25519PublicKey(secret).toB64u(),
    )

    return Unlocked(account, ByteArray(32) { (number + 100).toByte() }, secret)
}

/** Holds records like the server does, and answers like docs/openapi.yaml. Each client sees it as its own account. */
class FakeVaultServer(private vararg val users: Unlocked) {
    val records = linkedMapOf<String, JSONObject>()
    var pageSize = 200
    var cursorExpired = false

    /** The folder document of each account: its data and revision. */
    val folders = mutableMapOf<String, Pair<String, Int>>()

    fun vault(me: Unlocked, seen: SeenStore = MemorySeenStore(), pins: Pins = Pins(MemoryPinStore())) =
        Vault(client(me), me, seen, pins)

    fun client(me: Unlocked) = ApiClient(HttpTransport { handle(me.account.id, it) }, "https://s.test")

    private var sequence = 0

    private fun handle(viewer: String, request: HttpRequest): HttpResponse {
        val uri = URI(request.url)
        val path = uri.path.removePrefix("/v1/").split('/')
        val body = request.body?.let(::JSONObject)
        val ifMatch = request.headers["If-Match"]?.trim('"')?.toInt()

        return when {
            path == listOf("account", "folders") && request.method == "GET" -> {
                val stored = folders[viewer]
                ok(JSONObject().put("data", stored?.first ?: JSONObject.NULL).put("revision", stored?.second ?: 0))
            }
            path == listOf("account", "folders") -> {
                val revision = folders[viewer]?.second ?: 0
                if (body!!.getInt("expectedRevision") != revision) {
                    HttpResponse(412, "{}")
                } else {
                    folders[viewer] = body.getString("data") to revision + 1
                    ok(JSONObject().put("revision", revision + 1))
                }
            }
            path == listOf("directory") -> ok(
                JSONObject().put(
                    "items",
                    JSONArray(
                        users.map {
                            JSONObject().put("id", it.account.id).put("name", it.account.name)
                                .put("email", it.account.email).put("publicKey", it.account.publicKey)
                        },
                    ),
                ),
            )
            request.method == "GET" && path.size == 1 -> feed(viewer, uri.query.orEmpty())
            request.method == "GET" -> ok(view(viewer, records.getValue(path[1])))
            request.method == "POST" && path.size == 1 -> create(viewer, body!!)
            path.getOrNull(2) == "rotate" -> write(path[1], ifMatch) { record ->
                record.put("key", body!!.getString("key")).put("data", body.getString("data"))
                val shares = body.getJSONArray("shares")
                val kept = JSONObject()
                for (i in 0 until shares.length()) {
                    kept.put(shares.getJSONObject(i).getString("recipientId"), shares.getJSONObject(i))
                }
                val old = record.getJSONObject("shares")
                old.keys().asSequence().toList().filter { !kept.has(it) }.forEach { old.getJSONObject(it).put("ended", true) }
                kept.keys().forEach { old.put(it, kept.getJSONObject(it)) }
                record.put("revision", record.getInt("revision") + 1)
            }.let { if (it.status == 200) ok(view(viewer, records.getValue(path[1]))) else it }
            path.getOrNull(2) == "shares" && request.method == "POST" -> {
                val recipient = body!!.getString("recipientId")
                touch(records.getValue(path[1])).getJSONObject("shares").put(recipient, body)
                ok(shareJson(body))
            }
            path.getOrNull(2) == "shares" -> {
                touch(records.getValue(path[1])).getJSONObject("shares").getJSONObject(path[3]).put("ended", true)
                HttpResponse(204, "")
            }
            request.method == "PUT" -> write(path[1], ifMatch) {
                it.put("data", body!!.getString("data")).put("revision", it.getInt("revision") + 1)
            }.let { if (it.status == 200) ok(view(viewer, records.getValue(path[1]))) else it }
            else -> write(path[1], ifMatch) {
                it.put("deleted", true).put("revision", it.getInt("revision") + 1)
            }
        }
    }

    private fun ok(json: JSONObject) = HttpResponse(200, json.toString())

    private fun problem(status: Int) = HttpResponse(status, "{}")

    fun touch(record: JSONObject): JSONObject = record.put("seq", ++sequence)

    private fun write(id: String, ifMatch: Int?, change: (JSONObject) -> Unit): HttpResponse {
        val record = records.getValue(id)
        if (record.getInt("revision") != ifMatch) return problem(412)
        change(touch(record))

        return HttpResponse(200, "{}")
    }

    private fun create(viewer: String, body: JSONObject): HttpResponse {
        val record = touch(body.put("ownerId", viewer).put("revision", 1).put("shares", JSONObject()))
        records[record.getString("id")] = record

        return HttpResponse(201, view(viewer, record).toString())
    }

    private fun feed(viewer: String, query: String): HttpResponse {
        val since = Regex("since=(\\d+)").find(query)?.groupValues?.get(1)?.toInt()
        if (since != null && cursorExpired) {
            cursorExpired = false

            return problem(410)
        }
        val changed = records.values
            .filter { it.getString("ownerId") == viewer || it.getJSONObject("shares").has(viewer) }
            .filter { if (since == null) view(viewer, it).isNull("deletedAt") else it.getInt("seq") > since }
            .sortedBy { it.getInt("seq") }
        val page = changed.take(pageSize)
        val cursor = page.lastOrNull()?.getInt("seq") ?: since ?: 0

        return ok(
            JSONObject()
                .put("records", JSONArray(page.map { view(viewer, it) }))
                .put("cursor", cursor.toString())
                .put("hasMore", changed.size > page.size),
        )
    }

    private fun shareJson(share: JSONObject) =
        JSONObject().put("recipientId", share.getString("recipientId")).put("access", share.getString("access"))

    private fun view(viewer: String, record: JSONObject): JSONObject {
        val owner = record.getString("ownerId") == viewer
        val share = record.getJSONObject("shares").optJSONObject(viewer)
        val live = !record.optBoolean("deleted") && (owner || (share != null && !share.optBoolean("ended")))
        val shares = record.getJSONObject("shares")
        val out = JSONObject()
            .put("id", record.getString("id"))
            .put("ownerId", record.getString("ownerId"))
            .put("revision", record.getInt("revision"))
            .put("access", if (owner) "owner" else share!!.getString("access"))
            .put("keyType", if (owner) "vault" else "share")
            .put("key", if (!live) JSONObject.NULL else if (owner) record.getString("key") else share!!.getString("key"))
            .put("data", if (live) record.getString("data") else JSONObject.NULL)
            .put("createdAt", "2026-01-01T00:00:00Z")
            .put("updatedAt", "2026-01-01T00:00:00Z")
            .put("deletedAt", if (live) JSONObject.NULL else "2026-01-02T00:00:00Z")
        if (owner) {
            val liveShares = shares.keys().asSequence().map { shares.getJSONObject(it) }.filter { !it.optBoolean("ended") }
            out.put("shares", JSONArray(liveShares.map(::shareJson).toList()))
        } else {
            val ownerUser = users.first { it.account.id == record.getString("ownerId") }
            out.put("ownerPublicKey", ownerUser.account.publicKey)
        }

        return out
    }
}
