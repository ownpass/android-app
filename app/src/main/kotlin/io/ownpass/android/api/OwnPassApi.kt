package io.ownpass.android.api

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

const val CLIENT_ID = "android-app"

class ApiException(val status: Int, message: String) : IOException(message)

/** A credential as the server stores it: [encrypted] is opaque to the server. */
data class StoredCredential(val id: String, val url: String, val title: String, val encrypted: String)

class OwnPassApi(private val transport: HttpTransport) {

    /**
     * Accepts either the control panel address (which publishes the API address in
     * assets/config.json, like the browser extension reads it) or the API address itself.
     */
    fun resolveServer(input: String): String {
        val entered = normalizeUrl(input)
        val response = transport.execute(HttpRequest("GET", "$entered/assets/config.json"))
        val configured = if (response.status == 200) {
            try {
                JSONObject(response.body).optString("server_url")
            } catch (e: JSONException) {
                ""
            }
        } else {
            ""
        }

        return if (configured.isEmpty()) entered else normalizeUrl(configured)
    }

    /** Returns the access token. */
    fun login(server: String, username: String, password: String): String {
        val body = JSONObject()
            .put("grant_type", "password")
            .put("client_id", CLIENT_ID)
            .put("username", username)
            .put("password", password)

        return send("POST", "$server/oauth", body = body).getString("access_token")
    }

    /** Returns the id of the new device. The server mails an activation code. */
    fun registerDevice(server: String, token: String, name: String, description: String): String {
        val body = JSONObject().put("name", name).put("description", description)

        return send("POST", "$server/user/device", token, body = body).getString("id")
    }

    fun activateDevice(server: String, token: String, code: String) {
        send("POST", "$server/device/activate", token, body = JSONObject().put("code", code))
    }

    fun credentials(server: String, token: String, deviceId: String): List<StoredCredential> {
        val result = mutableListOf<StoredCredential>()
        var page = 1
        do {
            // The page number is built here so the token never follows a link from the response.
            val json = send("GET", "$server/user/credential?page=$page", token, deviceId)
            val items = json.optJSONObject("_embedded")?.optJSONArray("user_credential")
            for (i in 0 until (items?.length() ?: 0)) {
                result += parseCredential(items!!.getJSONObject(i))
            }
            page++
        } while (json.optJSONObject("_links")?.has("next") == true && page <= MAX_PAGES)

        return result
    }

    fun createCredential(
        server: String,
        token: String,
        deviceId: String,
        url: String,
        title: String,
        encrypted: String,
    ): StoredCredential {
        val body = JSONObject()
            .put("raw_url", url)
            .put("title", title)
            .put("description", "")
            .put("credentials", encrypted)

        return parseCredential(send("POST", "$server/user/credential", token, deviceId, body))
    }

    fun deleteCredential(server: String, token: String, deviceId: String, id: String) {
        send("DELETE", "$server/user/credential/$id", token, deviceId)
    }

    private fun parseCredential(json: JSONObject) = StoredCredential(
        id = json.getString("id"),
        url = json.text("urlRaw"),
        title = json.text("title"),
        encrypted = json.text("credentials"),
    )

    private fun JSONObject.text(name: String) = if (isNull(name)) "" else optString(name)

    private fun send(
        method: String,
        url: String,
        token: String? = null,
        deviceId: String? = null,
        body: JSONObject? = null,
    ): JSONObject {
        val headers = buildMap {
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
            if (token != null) put("Authorization", "Bearer $token")
            if (deviceId != null) put("X-OwnPass-Device", deviceId)
        }
        val response = transport.execute(HttpRequest(method, url, headers, body?.toString()))
        val json = try {
            if (response.body.isBlank()) JSONObject() else JSONObject(response.body)
        } catch (e: JSONException) {
            null
        }

        if (response.status !in 200..299) {
            val message = json?.optString("error_description").orEmpty()
                .ifEmpty { json?.optString("detail").orEmpty() }
                .ifEmpty { "The server answered with status ${response.status}." }
            throw ApiException(response.status, message)
        }

        return json ?: throw ApiException(response.status, "This does not look like an OwnPass server.")
    }

    companion object {
        private const val MAX_PAGES = 200

        /** Adds https:// when no scheme is given and refuses plain HTTP. */
        fun normalizeUrl(input: String): String {
            val trimmed = input.trim().trimEnd('/')
            require(trimmed.isNotEmpty()) { "Enter the server address." }
            require(!trimmed.startsWith("http://", ignoreCase = true)) { "OwnPass requires HTTPS." }

            return if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else "https://$trimmed"
        }
    }
}
