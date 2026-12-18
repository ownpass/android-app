package io.ownpass.android.domain

import java.net.URI

/**
 * Where the user is filling in a form. A web page is identified by its host,
 * a native app by androidapp://<package>.
 */
object SiteMatcher {
    fun hostOf(url: String): String? = try {
        URI(url.trim()).host?.lowercase()
    } catch (e: Exception) {
        null
    }

    fun appUrl(packageName: String) = "androidapp://$packageName"

    /** Exact host, ignoring a leading "www.". Subdomains are different sites. */
    fun matches(storedUrl: String, targetUrl: String): Boolean {
        val stored = hostOf(storedUrl)?.removePrefix("www.") ?: return false
        val target = hostOf(targetUrl)?.removePrefix("www.") ?: return false
        val sameKind = storedUrl.startsWith("androidapp:") == targetUrl.startsWith("androidapp:")

        return sameKind && stored == target
    }
}
