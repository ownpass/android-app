package io.ownpass.android.ui

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.ownpass.android.OwnPassApp
import io.ownpass.android.data.Step
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shared by the app itself and the autofill picker: the steps up to an unlocked vault. */
abstract class VaultActivity : ComponentActivity() {
    protected val app get() = application as OwnPassApp
    protected val vault get() = app.vault

    protected var busy by mutableStateOf(false)
    protected var message by mutableStateOf<String?>(null)

    /** The vault is not observable, so this is bumped to redraw after it changes. */
    protected var revision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No screenshots, screen recording or recents thumbnail of passwords.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            OwnPassTheme {
                revision
                Gate { Unlocked() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vault.onReturn()
        revision++
    }

    override fun onStop() {
        super.onStop()
        vault.onLeave()
    }

    @Composable
    protected abstract fun Unlocked()

    protected fun run(action: () -> Unit, onSuccess: () -> Unit = {}) {
        if (busy) return
        busy = true
        message = null
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                onSuccess()
            } catch (e: Exception) {
                message = e.message ?: "Something went wrong."
            } finally {
                busy = false
                revision++
            }
        }
    }

    protected fun signOut() {
        app.biometrics.disable()
        vault.signOut()
        message = null
        revision++
    }

    @Composable
    private fun Gate(unlocked: @Composable () -> Unit) {
        val cancel = { vault.lock(); message = null; revision += 1 }

        when (vault.step) {
            Step.LOGIN -> LoginScreen(
                account = vault.account,
                message = message,
                busy = busy,
                onLogin = { server, username, password -> run({ vault.login(server, username, password) }) },
                onBiometric = if (app.biometrics.isEnabled) ::unlockWithBiometrics else null,
                onSignOut = ::signOut,
            )

            Step.REGISTER_DEVICE -> RegisterDeviceScreen(
                defaultName = Build.MODEL,
                message = message,
                busy = busy,
                onRegister = { run({ vault.registerDevice(it) }) },
                onCancel = cancel,
            )

            Step.ACTIVATE_DEVICE -> ActivateDeviceScreen(
                message = message,
                busy = busy,
                onActivate = { run({ vault.activateDevice(it) }) },
                onRegisterAgain = { vault.forgetDevice(); message = null; revision += 1 },
                onCancel = cancel,
            )

            Step.UNLOCKED -> unlocked()
        }
    }

    private fun unlockWithBiometrics() {
        val account = vault.account ?: return
        app.biometrics.unlock(this, onError = { message = it; revision++ }) { password ->
            run({ vault.login(account.server, account.username, password) })
        }
    }
}
