package io.ownpass.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ownpass.android.data.Credential

class MainActivity : VaultActivity() {
    private var adding by mutableStateOf(false)
    private var opened by mutableStateOf<Credential?>(null)

    @Composable
    override fun Unlocked() {
        if (adding) {
            BackHandler { adding = false }
            AddScreen(
                message = message,
                busy = busy,
                onSave = { url, title, identity, secret ->
                    run({ vault.add(url, title, identity, secret) }) { adding = false }
                },
                onCancel = { adding = false; message = null },
            )
            return
        }

        VaultScreen(
            credentials = vault.credentials,
            unreadable = vault.unreadable,
            message = message,
            busy = busy,
            biometricEnabled = app.biometrics.isEnabled,
            onAdd = { message = null; adding = true },
            onOpen = { opened = it },
            onRefresh = { run({ vault.refresh() }) },
            onToggleBiometric = ::toggleBiometric,
            onAutofill = ::openAutofillSettings,
            onLock = { vault.lock(); opened = null; revision++ },
            onSignOut = { opened = null; signOut() },
        )

        opened?.let { credential ->
            CredentialDialog(
                credential = credential,
                onCopy = ::copy,
                onDelete = { run({ vault.delete(credential.id) }) { opened = null } },
                onClose = { opened = null },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        if (vault.credentials.isEmpty()) opened = null
    }

    private fun copy(label: String, value: String, sensitive: Boolean) {
        val clip = ClipData.newPlainText(label, value)
        if (sensitive) {
            // Keeps the value out of the clipboard preview.
            clip.description.extras = PersistableBundle().apply {
                // The key is ignored before Android 13.
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(this, "$label copied", Toast.LENGTH_SHORT).show()
    }

    /** Biometric unlock stores the password, so ask for it again rather than keeping a copy around. */
    private fun toggleBiometric() {
        if (app.biometrics.isEnabled) {
            app.biometrics.disable()
            revision++
            return
        }
        askPassword(this) { password ->
            val account = vault.account ?: return@askPassword
            run({ vault.login(account.server, account.username, password) }) {
                app.biometrics.enable(this, password) { message = it; revision++ }
            }
        }
    }

    private fun openAutofillSettings() {
        val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:$packageName"))
        try {
            // Android only accepts this request when it is started for a result.
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 0)
        } catch (e: Exception) {
            message = "Choose OwnPass as autofill service in the Android settings."
        }
    }
}
