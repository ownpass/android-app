@file:Suppress("DEPRECATION") // RemoteViews presentations are needed for Android 9 to 12.

package io.ownpass.android.autofill

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.service.autofill.Dataset
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ownpass.android.R
import io.ownpass.android.data.Credential
import io.ownpass.android.domain.SiteMatcher
import io.ownpass.android.ui.ControlShape
import io.ownpass.android.ui.CredentialList
import io.ownpass.android.ui.Header
import io.ownpass.android.ui.Message
import io.ownpass.android.ui.VaultActivity

/** Opened by Android to pick a credential for a form, or to save a submitted one. */
class AutofillActivity : VaultActivity() {
    private val url get() = intent.getStringExtra(EXTRA_URL).orEmpty()

    @Composable
    override fun Unlocked() {
        if (intent.hasExtra(EXTRA_SAVE_PASSWORD)) Save() else Pick()
    }

    @Composable
    private fun Pick() {
        var showAll by remember { mutableStateOf(false) }
        val matching = vault.credentials.filter { SiteMatcher.matches(it.url, url) }

        Column(Modifier.navigationBarsPadding()) {
            Header("Fill password")
            Column(Modifier.padding(16.dp)) {
                Text("For $url")
                if (matching.isEmpty() && !showAll) Text("You have no password stored for this address.")
                if (showAll) Text("Check that you trust this address before you fill in a password from another site.")
                TextButton({ showAll = !showAll }) { Text(if (showAll) "Show matching only" else "Show all passwords") }
            }
            CredentialList(if (showAll) vault.credentials else matching, ::fill)
        }
    }

    @Composable
    private fun Save() {
        val username = intent.getStringExtra(EXTRA_SAVE_USERNAME).orEmpty()
        val password = intent.getStringExtra(EXTRA_SAVE_PASSWORD).orEmpty()
        val exists = vault.credentials.any {
            SiteMatcher.matches(it.url, url) && it.identity == username && it.secret == password
        }

        Column {
            Header("Save password")
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(url)
                Text(username)
                if (exists) Text("This password is already in your vault.")
                Message(message)
                if (!exists) {
                    Button(
                        onClick = { run({ vault.add(url, "", username, password) }, ::finish) },
                        enabled = !busy,
                        shape = ControlShape,
                    ) {
                        Text("Save to OwnPass")
                    }
                }
                TextButton(::finish) { Text("Close") }
            }
        }
    }

    private fun fill(credential: Credential) {
        val presentation = RemoteViews(packageName, R.layout.autofill_item)
        val dataset = Dataset.Builder(presentation)
        intent.getParcelableExtraCompat(EXTRA_USERNAME_ID)?.let {
            dataset.setValue(it, AutofillValue.forText(credential.identity))
        }
        intent.getParcelableExtraCompat(EXTRA_PASSWORD_ID)?.let {
            dataset.setValue(it, AutofillValue.forText(credential.secret))
        }
        setResult(Activity.RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset.build()))
        finish()
    }

    private fun Intent.getParcelableExtraCompat(name: String): AutofillId? = getParcelableExtra(name)

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_USERNAME_ID = "username_id"
        private const val EXTRA_PASSWORD_ID = "password_id"
        private const val EXTRA_SAVE_USERNAME = "save_username"
        private const val EXTRA_SAVE_PASSWORD = "save_password"

        fun fillIntent(context: Context, form: LoginForm): Intent =
            Intent(context, AutofillActivity::class.java)
                .putExtra(EXTRA_URL, form.url)
                .putExtra(EXTRA_USERNAME_ID, form.usernameId)
                .putExtra(EXTRA_PASSWORD_ID, form.passwordId)

        fun saveIntent(context: Context, url: String, username: String, password: String): Intent =
            Intent(context, AutofillActivity::class.java)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_SAVE_USERNAME, username)
                .putExtra(EXTRA_SAVE_PASSWORD, password)
    }
}
