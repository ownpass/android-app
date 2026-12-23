package io.github.ownpass.android.autofill

import android.text.InputType
import io.github.ownpass.android.domain.appUrl

/** What is known of one text field on the screen. [domain] and [scheme] are only set inside web pages. */
data class FieldInfo<T>(
    val id: T,
    val hints: List<String> = emptyList(),
    val htmlType: String? = null,
    val autocomplete: String = "",
    val name: String = "",
    val inputType: Int = 0,
    val value: String = "",
    val domain: String? = null,
    val scheme: String? = null,
)

/** A sign in, registration or password change form. */
data class Form<T>(
    /** The website, or androidapp://<package>. */
    val url: String,
    val usernameId: T?,
    /** The field an existing password goes in. Null when filling one could overwrite a new password. */
    val passwordId: T?,
    /** The field whose value is worth saving. */
    val savePasswordId: T?,
    val username: String,
    val password: String,
)

// Only these may tell which website is on screen. Any app can claim a web domain.
private val BROWSERS = setOf(
    "com.android.chrome", "com.chrome.beta", "org.mozilla.firefox", "org.mozilla.fenix",
    "org.mozilla.focus", "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
    "com.sec.android.app.sbrowser", "com.vivaldi.browser", "com.duckduckgo.mobile.android",
)

private val FieldInfo<*>.isPassword: Boolean
    get() {
        if (htmlType == "password" || hints.any { it.contains("password", ignoreCase = true) }) return true
        val variation = inputType and (InputType.TYPE_MASK_CLASS or InputType.TYPE_MASK_VARIATION)

        return variation == InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

private val FieldInfo<*>.isNewPassword
    get() = autocomplete.contains("new-password") || hints.any { it.contains("newpassword", ignoreCase = true) }

private val FieldInfo<*>.saysUsername
    get() = autocomplete.contains("username") || hints.any { it.contains("username", ignoreCase = true) }

/** For a page that only asks for the name. A search box must not match. */
private val FieldInfo<*>.looksLikeUsername: Boolean
    get() {
        if (saysUsername || htmlType == "email" || hints.any { it.contains("email", ignoreCase = true) }) return true
        val variation = inputType and (InputType.TYPE_MASK_CLASS or InputType.TYPE_MASK_VARIATION)
        if (variation == InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) return true

        return htmlType in setOf("text", "tel") && Regex("user|login|email", RegexOption.IGNORE_CASE).containsMatchIn(name)
    }

/** [fields] are the text fields in the order they are on the screen. Null when there is nothing to do here. */
fun <T> analyzeForm(packageName: String, fields: List<FieldInfo<T>>): Form<T>? {
    val anchor = fields.firstOrNull { it.isPassword && !it.isNewPassword }
        ?: fields.firstOrNull { it.isPassword }
        ?: fields.firstOrNull { !it.isPassword && it.looksLikeUsername }
        ?: return null
    val url = if (packageName in BROWSERS) {
        // Without a domain this is the browser's own screen. A login for "the browser" would fit every website.
        val domain = anchor.domain?.takeIf { it.isNotEmpty() } ?: return null
        "${anchor.scheme?.takeIf { it.isNotEmpty() } ?: "https"}://$domain"
    } else {
        appUrl(packageName)
    }
    // A frame from another site on the same screen gets nothing.
    val here = fields.filter { packageName !in BROWSERS || (it.domain == anchor.domain && it.scheme == anchor.scheme) }

    val passwords = here.filter { it.isPassword }
    // More than one password field without a hint is a registration or change form.
    val target = passwords.firstOrNull { it.autocomplete.contains("current-password") }
        ?: passwords.singleOrNull()?.takeUnless { it.isNewPassword }
    val save = passwords.firstOrNull { it.isNewPassword && it.value.isNotEmpty() }
        ?: passwords.firstOrNull { field -> field.value.isNotEmpty() && passwords.count { it.value == field.value } > 1 }
        ?: passwords.firstOrNull { it.value.isNotEmpty() }
        ?: target ?: passwords.firstOrNull()

    val username = if (passwords.isEmpty()) {
        anchor
    } else {
        val before = here.takeWhile { !it.isPassword }
        before.lastOrNull { it.saysUsername } ?: before.lastOrNull { it.looksLikeUsername } ?: before.lastOrNull()
    }

    return Form(url, username?.id, target?.id, save?.id, username?.value.orEmpty(), save?.value.orEmpty())
}
