package io.github.ownpass.android.autofill

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

data class Browser(val packageName: String, val label: String)

// Chromium browsers fill with their own autofill until the person switches them over.
// Each one also has to be listed under <queries> in the manifest.
private val CHROMIUM_BROWSERS = listOf(
    "com.android.chrome", "com.chrome.beta", "com.vivaldi.browser", "com.brave.browser",
    "com.microsoft.emmx", "com.opera.browser",
)

/** [state] is what a browser says: 0 for its own autofill, 1 for the one of Android, null when it does not say. */
fun notUsingAndroidAutofill(packages: List<String>, state: (String) -> Int?): List<String> =
    packages.filter { state(it) == 0 }

/** The installed browsers that will not ask OwnPass. Asking may start them, so not for the main thread. */
fun browsersToSwitch(context: Context): List<Browser> =
    notUsingAndroidAutofill(CHROMIUM_BROWSERS) { autofillState(context, it) }.mapNotNull { name ->
        try {
            val info = context.packageManager.getApplicationInfo(name, 0)
            Browser(name, context.packageManager.getApplicationLabel(info).toString())
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

/** The autofill settings of [browser]. */
fun browserAutofillSettings(browser: Browser): Intent =
    Intent(Intent.ACTION_APPLICATION_PREFERENCES)
        .addCategory(Intent.CATEGORY_DEFAULT)
        .addCategory(Intent.CATEGORY_APP_BROWSER)
        .addCategory(Intent.CATEGORY_PREFERENCE)
        .setPackage(browser.packageName)

private fun autofillState(context: Context, packageName: String): Int? {
    val uri = Uri.parse("content://$packageName.AutofillThirdPartyModeContentProvider/autofill_third_party_mode")

    // Another app answers this: whatever goes wrong there must not take OwnPass down.
    return runCatching {
        context.contentResolver.query(uri, arrayOf("autofill_third_party_state"), null, null, null)?.use {
            if (it.moveToFirst()) it.getInt(0) else null
        }
    }.getOrNull()
}
