package io.github.ownpass.android.domain

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.api.Auth
import org.json.JSONObject
import java.io.IOException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

private val PUBLIC_NAME = Regex("\\.[a-z][a-z0-9-]+$")

/** The domain whose icon belongs to a website field, or null when it is not a public website. */
fun iconDomain(value: String): String? {
    val origin = originOf(value) ?: return null
    val host = origin.substringAfter("://").substringBefore(':')

    return host.takeIf { PUBLIC_NAME.containsMatchIn(it) }
}

/**
 * Website icons, fetched by the OwnPass server. They are kept in memory only, since stored icons would tell what is in
 * the vault. Make a new one after unlocking. [load] blocks, so run it off the main thread.
 */
class SiteIcons(private val api: ApiClient) {
    /** By domain. An empty array stands for a website without an icon. */
    private val found = ConcurrentHashMap<String, ByteArray>()

    @Volatile
    private var enabled: Boolean? = null

    /** What [load] found earlier, without asking anybody. */
    fun cached(url: String): ByteArray? = iconDomain(url)?.let { found[it] }?.takeIf { it.isNotEmpty() }

    fun load(url: String): ByteArray? {
        val domain = iconDomain(url) ?: return null
        val known = found[domain]
        if (known != null) return known.takeIf { it.isNotEmpty() }

        return try {
            if (!wanted()) return null
            val icon = api.json("POST", "/v1/icons", JSONObject().put("domain", domain)).optJSONObject("icon")
            val bytes = icon?.let { Base64.getDecoder().decode(it.getString("data")) } ?: ByteArray(0)
            found[domain] = bytes
            bytes.takeIf { it.isNotEmpty() }
        } catch (e: IOException) {
            // Without a connection, or over the limit: the type icon stays, and it is asked again later.
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** The server does icons, and the account did not turn them off. */
    private fun wanted(): Boolean = enabled ?: (
        api.json("GET", "/v1/server", auth = Auth.NONE).optBoolean("icons") &&
            api.json("GET", "/v1/account").optBoolean("websiteIcons", true)
        ).also { enabled = it }
}
