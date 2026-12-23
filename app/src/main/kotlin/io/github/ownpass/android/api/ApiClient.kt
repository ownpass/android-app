package io.github.ownpass.android.api

import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/** The tokens of a full session. They only ever live in memory. */
data class Tokens(val access: String, val refresh: String) {
    override fun toString() = "Tokens(hidden)"

    companion object {
        fun from(json: JSONObject) = Tokens(json.getString("accessToken"), json.getString("refreshToken"))
    }
}

/** Which token a request carries. */
enum class Auth { NONE, ACCESS, PENDING }

/**
 * The HTTP client of one server. An access token that the server refuses is refreshed once, and concurrent calls share
 * that refresh: using an old refresh token twice makes the server revoke the whole session.
 * Calls block on the network, so run them off the main thread.
 */
class ApiClient(private val transport: HttpTransport, val server: String) {
    private val refreshLock = Any()

    @Volatile
    private var tokens: Tokens? = null

    @Volatile
    private var pending: String? = null

    /** Called when the session cannot be refreshed any more. */
    var onSessionLost: () -> Unit = {}

    @Synchronized
    fun setSession(session: Tokens?) {
        tokens = session
        pending = null
    }

    @Synchronized
    fun setPending(token: String) {
        pending = token
    }

    /** Returns the response body, which is empty for 204. */
    fun send(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Auth = Auth.ACCESS,
        query: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
    ): String {
        val session = tokens
        val token = when (auth) {
            Auth.NONE -> null
            Auth.ACCESS -> session?.access
            Auth.PENDING -> pending
        }
        var response = once(method, path, body, token, query, headers)
        if (response.status == 401 && auth == Auth.ACCESS && session != null && refresh(session)) {
            response = once(method, path, body, tokens?.access, query, headers)
        }
        if (response.status !in 200..299) throw problem(response)

        return response.body
    }

    fun json(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Auth = Auth.ACCESS,
        query: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
    ): JSONObject = parse { JSONObject(send(method, path, body, auth, query, headers)) }

    /** Exchanges the refresh token of [used]. Returns false when the session is gone. */
    private fun refresh(used: Tokens): Boolean = synchronized(refreshLock) {
        val current = tokens ?: return false
        // Another call refreshed while this one was waiting.
        if (current !== used) return true

        val response = once("POST", "/v1/auth/refresh", JSONObject().put("refreshToken", used.refresh), null, emptyMap())
        if (response.status in 200..299) {
            val renewed = parse { Tokens.from(JSONObject(response.body)) }

            return replace(used, renewed)
        }
        // A rate limit or a server fault says nothing about the token, so the session stays.
        if (response.status !in listOf(400, 401, 403)) throw problem(response)
        if (replace(used, null)) onSessionLost()

        return false
    }

    /** Does nothing when the session was ended or replaced in the meantime. */
    @Synchronized
    private fun replace(expected: Tokens, next: Tokens?): Boolean {
        if (tokens !== expected) return false
        tokens = next

        return true
    }

    private fun once(
        method: String,
        path: String,
        body: JSONObject?,
        token: String?,
        query: Map<String, String>,
        extra: Map<String, String> = emptyMap(),
    ): HttpResponse {
        val headers = buildMap {
            putAll(extra)
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
            if (token != null) put("Authorization", "Bearer $token")
        }
        val search = query.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        val url = server + path + if (search.isEmpty()) "" else "?$search"

        return transport.execute(HttpRequest(method, url, headers, body?.toString()))
    }

    private fun problem(response: HttpResponse): ApiException {
        val json = try {
            JSONObject(response.body)
        } catch (e: JSONException) {
            JSONObject()
        }
        val errors = json.optJSONArray("errors")
        val message = json.optString("detail").ifEmpty { json.optString("title") }
            .ifEmpty { "The server answered with status ${response.status}." }

        return ApiException(
            response.status,
            message,
            json.optString("code").ifEmpty { "error" },
            List(errors?.length() ?: 0) { i ->
                val error = errors!!.getJSONObject(i)
                FieldError(error.optString("field"), error.optString("message"))
            },
        )
    }

    private fun <T> parse(read: () -> T): T = try {
        read()
    } catch (e: JSONException) {
        throw ApiException(200, "This does not look like an OwnPass server.", "bad_response")
    }
}
