package io.github.ownpass.android.ui.main

import androidx.compose.foundation.Image
import io.github.ownpass.android.ui.GreenTint
import io.github.ownpass.android.ui.GreenDark
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.R
import io.github.ownpass.android.api.normalizeServerUrl
import io.github.ownpass.android.session.LoginStep
import io.github.ownpass.android.ui.Green
import io.github.ownpass.android.ui.Muted

@Composable
private fun Intro(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(R.drawable.ic_mark), null,
            Modifier.size(72.dp).background(Green, RoundedCornerShape(18.dp)),
        )
        Text(title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall)
        Text(
            text, Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp), color = Muted,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun LoginForm(app: AppController, onForgot: (String) -> Unit) {
    var server by rememberSaveable { mutableStateOf(app.lastLogin?.server.orEmpty()) }
    var email by rememberSaveable { mutableStateOf(app.lastLogin?.email.orEmpty()) }
    // Deliberately not saveable: the password must not end up in saved instance state.
    var password by remember { mutableStateOf("") }

    Page("") {
        Intro("OwnPass", "Log in to your own server")
        Input(server, { server = it }, "Server", KeyboardType.Uri)
        Input(email, { email = it }, "E-mail address", KeyboardType.Email)
        Input(password, { password = it }, "Master password", secret = true)
        Problem(app.message)
        Primary(
            if (app.busy) "Please wait" else "Log in",
            enabled = !app.busy && server.isNotBlank() && email.isNotBlank() && password.isNotEmpty(),
        ) { app.login(server, email, password) }
        TextButton(
            {
                try {
                    onForgot(normalizeServerUrl(server))
                } catch (e: IllegalArgumentException) {
                    app.message = e.message
                }
            },
            Modifier.fillMaxWidth(), enabled = server.isNotBlank(),
        ) { Text("I forgot my password") }
    }
}

@Composable
fun LoginStepForm(app: AppController, step: LoginStep, deviceName: String) {
    var name by rememberSaveable { mutableStateOf(deviceName) }
    var code by rememberSaveable(step) { mutableStateOf("") }
    val email = app.lastLogin?.email.orEmpty()

    Page("", onBack = app::cancelLogin) {
        when (step) {
            is LoginStep.Device -> {
                Intro("Approve this phone", "This phone is new to your account. We will send a code to:\n$email")
                Input(name, { name = it }, "Device name")
                Problem(app.message)
                Primary("Send the code", enabled = !app.busy && name.isNotBlank()) { app.registerDevice(name) }
            }

            is LoginStep.Code -> {
                Intro("Approve this phone", "Enter the code we sent to:\n$email")
                Input(code, { code = it }, "Activation code")
                Problem(app.message)
                Primary("Approve phone", enabled = !app.busy && code.isNotBlank()) { app.activate(step.deviceId, code) }
                TextButton({ app.resendCode(step.deviceId) }, Modifier.fillMaxWidth()) { Text("Send a new code") }
            }

            is LoginStep.Mfa -> {
                Intro("Two-step verification", "Enter the code from your authenticator app.")
                Input(code, { code = it }, "Code", KeyboardType.Number)
                Problem(app.message)
                Primary("Continue", enabled = !app.busy && code.isNotBlank()) { app.verifyMfa(code) }
            }

            is LoginStep.Done -> Unit
        }
    }
}

@Composable
fun UnlockForm(app: AppController) {
    var password by remember { mutableStateOf("") }
    val last = app.lastLogin

    val activity = LocalActivity.current
    val biometric = app.biometricOn
    var asked by rememberSaveable { mutableStateOf(app.lockedByHand) }

    // Only on a screen the person looks at: a prompt behind the lock screen is cancelled at once.
    LifecycleResumeEffect(biometric) {
        if (biometric && !asked && activity != null) {
            asked = true
            app.unlockWithBiometrics(activity)
        }
        onPauseOrDispose {}
    }

    Page("") {
        Intro("Vault locked", listOfNotNull(last?.email, last?.server?.substringAfter("://")).joinToString("\n"))
        if (biometric && activity != null) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    { app.unlockWithBiometrics(activity) },
                    Modifier.size(96.dp).background(GreenTint, CircleShape), enabled = !app.busy,
                ) {
                    val label = if (app.screenLockOn) "Unlock with screen lock" else "Unlock with fingerprint"
                    Icon(Icons.Fingerprint, label, Modifier.size(52.dp), tint = GreenDark)
                }
                Text("Touch to unlock", Modifier.padding(top = 12.dp), fontWeight = FontWeight.Medium)
            }
        }
        Input(password, { password = it }, "Master password", secret = true)
        Problem(app.message)
        Primary(if (app.busy) "Please wait" else "Unlock", enabled = !app.busy && password.isNotEmpty()) {
            app.unlock(password)
        }
        TextButton(app::logout, Modifier.fillMaxWidth()) { Text("Log out") }
    }
}
