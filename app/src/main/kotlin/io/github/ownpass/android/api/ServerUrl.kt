package io.github.ownpass.android.api

/** Adds https:// when no scheme is given and refuses plain HTTP. */
fun normalizeServerUrl(input: String): String {
    val trimmed = input.trim().trimEnd('/')
    require(trimmed.isNotEmpty()) { "Enter the server address." }
    require(!trimmed.startsWith("http://", ignoreCase = true)) { "OwnPass requires HTTPS." }

    return if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else "https://$trimmed"
}
