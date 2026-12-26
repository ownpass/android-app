package io.github.ownpass.android.ui.main

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ownpass.android.autofill.Browser
import io.github.ownpass.android.autofill.browserAutofillSettings
import io.github.ownpass.android.security.BiometricUnlock
import io.github.ownpass.android.ui.Porcelain
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsPage(app: AppController, onWebPanel: () -> Unit) {
    val account = app.account ?: return
    val settings = app.settings
    val activity = LocalActivity.current
    // Android's chooser is a dialog: closing it only resumes this screen.
    LifecycleResumeEffect(Unit) {
        app.refreshAutofill()
        onPauseOrDispose {}
    }

    Page("Settings", bottom = { TabBar(app) }) {
        Card {
            Row(
                Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MarkTile(40.dp, 11.dp)
                Column {
                    Text(account.name, fontWeight = FontWeight.Bold)
                    Hint("${account.email} · ${app.lastLogin?.server?.substringAfter("://").orEmpty()}")
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                val synced = app.syncedAt?.let { "Synced at ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))}" }
                Hint(if (app.busy) "Syncing" else synced ?: "Not synced")
                TextButton(app::sync, enabled = !app.busy) { Text("Sync now") }
            }
        }
        Problem(app.message)

        SectionTitle("Security and filling in")
        Card {
            // One of the two is on at most: turning one on replaces the other.
            Toggle("Unlock with fingerprint", app.biometricOn && !app.screenLockOn) { on ->
                if (!on) app.turnOffBiometrics() else activity?.let { app.turnOnBiometrics(it) }
            }
            if (BiometricUnlock.SCREEN_LOCK_SUPPORTED) {
                HorizontalDivider(color = Porcelain)
                Toggle("Unlock with screen lock", app.screenLockOn) { on ->
                    if (!on) app.turnOffBiometrics() else activity?.let { app.turnOnBiometrics(it, screenLock = true) }
                }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    Hint(
                        "Your pattern, PIN or password, or your fingerprint. Anyone who knows your screen lock can " +
                            "open your vault.",
                    )
                }
            }
            HorizontalDivider(color = Porcelain)
            Choice(
                "Lock automatically", settings.lockAfterSeconds,
                listOf(0 to "As soon as you leave", 30 to "After 30 seconds away", 60 to "After 1 minute away"),
                app::setLockAfter,
            )
            HorizontalDivider(color = Porcelain)
            Choice(
                "Clear clipboard", settings.clipboardSeconds,
                listOf(10 to "After 10 seconds", 30 to "After 30 seconds", 60 to "After 1 minute"),
                settings::clipboardAfter,
            )
            HorizontalDivider(color = Porcelain)
            Toggle("Block screenshots", settings.blockScreenshots, settings::screenshots)
            HorizontalDivider(color = Porcelain)
            Column(
                Modifier.fillMaxWidth().clickable { activity?.let(::chooseAutofillService) }
                    .heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text("Autofill service")
                Hint(if (app.autofillOn) "On" else "Off")
            }
            app.browsersToSwitch.forEach { browser ->
                HorizontalDivider(color = Porcelain)
                Column(
                    Modifier.fillMaxWidth().clickable { activity?.let { openAutofillSettings(it, browser) } }
                        .heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("${browser.label} is not using OwnPass yet")
                    Hint("Choose \"Autofill using another service\" in its settings, then restart it.")
                }
            }
        }

        SectionTitle("Account")
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("Master password, recovery and devices")
                TextButton(onWebPanel) { Text("Open the web control panel") }
            }
        }
        TextButton(app::logout) { Text("Log out") }
    }
}

private fun openAutofillSettings(activity: Activity, browser: Browser) {
    try {
        activity.startActivity(browserAutofillSettings(browser))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(activity, "Open the autofill settings of ${browser.label}.", Toast.LENGTH_LONG).show()
    }
}

/** Android only lets the person choose this, on a screen of its own. */
private fun chooseAutofillService(activity: Activity) {
    val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:${activity.packageName}"))
    try {
        // Without a result request the screen does not know which app asks.
        activity.startActivityForResult(intent, 1)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(activity, "Choose OwnPass as autofill service in the Android settings.", Toast.LENGTH_LONG).show()
    }
}
