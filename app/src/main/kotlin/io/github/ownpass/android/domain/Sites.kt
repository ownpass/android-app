package io.github.ownpass.android.domain

import io.github.ownpass.android.vault.safeUrl
import java.net.URI

/**
 * Where a login belongs: a website by its origin, a native app as androidapp://<package>. The rules for websites are
 * those of the browser extension: scheme, host and port all have to be equal, so a subdomain is another site.
 */
private const val APP = "androidapp://"

fun appUrl(packageName: String) = "$APP$packageName"

/** The origin of an address. A bare host such as "example.com" means HTTPS. Null when it is no web address. */
fun originOf(value: String): String? {
    val text = value.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val url = safeUrl(if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(text)) text else "https://$text")
        ?: return null
    val uri = URI(url)
    val scheme = uri.scheme.lowercase()
    val host = uri.host?.lowercase() ?: return null
    val port = uri.port.takeUnless { it == -1 || it == if (scheme == "https") 443 else 80 }

    return "$scheme://$host" + (port?.let { ":$it" } ?: "")
}

/** Whether an address stored on an item is the website or app at [target]. */
fun sameSite(stored: String, target: String): Boolean {
    if (target.startsWith(APP)) return stored.trim() == target
    val origin = originOf(stored)

    return origin != null && origin == originOf(target)
}
