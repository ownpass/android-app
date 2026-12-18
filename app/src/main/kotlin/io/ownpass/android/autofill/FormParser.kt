package io.ownpass.android.autofill

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import io.ownpass.android.domain.SiteMatcher

class LoginForm(
    val url: String,
    val usernameId: AutofillId?,
    val passwordId: AutofillId,
    val username: String,
    val password: String,
)

object FormParser {
    // Only these may tell which website is on screen. Any app can claim a web domain.
    private val BROWSERS = setOf(
        "com.android.chrome", "com.chrome.beta", "org.mozilla.firefox", "org.mozilla.fenix",
        "org.mozilla.focus", "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
        "com.sec.android.app.sbrowser", "com.vivaldi.browser", "com.duckduckgo.mobile.android",
    )

    fun parse(structure: AssistStructure): LoginForm? {
        val packageName = structure.activityComponent.packageName
        val fields = mutableListOf<AssistStructure.ViewNode>()
        for (i in 0 until structure.windowNodeCount) {
            collect(structure.getWindowNodeAt(i).rootViewNode, fields)
        }

        val passwordIndex = fields.indexOfFirst(::isPassword)
        if (passwordIndex < 0) return null
        val password = fields[passwordIndex]
        // The username is the closest text field before the password.
        val username = fields.subList(0, passwordIndex).lastOrNull { !isPassword(it) }

        val domain = if (packageName in BROWSERS) password.webDomain else null
        val url = if (domain != null) "https://$domain" else SiteMatcher.appUrl(packageName)

        return LoginForm(
            url,
            username?.autofillId,
            password.autofillId ?: return null,
            username.text(),
            password.text(),
        )
    }

    private fun AssistStructure.ViewNode?.text(): String =
        this?.autofillValue?.takeIf { it.isText }?.textValue?.toString().orEmpty()

    private fun collect(node: AssistStructure.ViewNode, into: MutableList<AssistStructure.ViewNode>) {
        if (node.autofillType == View.AUTOFILL_TYPE_TEXT && node.autofillId != null) into += node
        for (i in 0 until node.childCount) collect(node.getChildAt(i), into)
    }

    private fun isPassword(node: AssistStructure.ViewNode): Boolean {
        if (node.autofillHints?.any { it.contains("password", ignoreCase = true) } == true) return true
        val html = node.htmlInfo?.attributes?.any { it.first == "type" && it.second == "password" }
        if (html == true) return true
        val variation = node.inputType and (InputType.TYPE_MASK_CLASS or InputType.TYPE_MASK_VARIATION)

        return variation == InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }
}
