@file:Suppress("DEPRECATION") // RemoteViews presentations are needed for Android 9 to 12.

package io.github.ownpass.android.autofill

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import io.github.ownpass.android.OwnPassApp
import io.github.ownpass.android.R
import io.github.ownpass.android.session.SessionState
import io.github.ownpass.android.ui.OwnPassTheme
import io.github.ownpass.android.ui.main.AppController
import io.github.ownpass.android.ui.main.FillSheet
import io.github.ownpass.android.ui.main.LoginForm
import io.github.ownpass.android.ui.main.LoginStepForm
import io.github.ownpass.android.ui.main.SaveLogin
import io.github.ownpass.android.ui.main.UnlockForm

/** Opened by Android over another app, to pick a login for its form or to save a submitted one. */
class AutofillActivity : ComponentActivity() {
    private val controller get() = (application as OwnPassApp).controller
    private val url get() = intent.getStringExtra(EXTRA_URL).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (controller.settings.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (savedInstanceState == null) controller.message = null
        setContent { OwnPassTheme(background = androidx.compose.ui.graphics.Color.Transparent) { Screen(controller) } }
    }

    override fun onStart() {
        super.onStart()
        controller.onReturn()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) controller.onLeave()
    }

    @Composable
    private fun Screen(app: AppController) {
        when (app.state) {
            SessionState.LOGGED_OUT -> {
                val step = app.step
                if (step == null) {
                    LoginForm(app) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
                } else {
                    BackHandler(onBack = app::cancelLogin)
                    LoginStepForm(app, step, Build.MODEL)
                }
            }

            SessionState.LOCKED -> UnlockForm(app)

            SessionState.UNLOCKED -> if (intent.hasExtra(EXTRA_SAVE_PASSWORD)) {
                SaveLogin(
                    app, url,
                    intent.getStringExtra(EXTRA_SAVE_USERNAME).orEmpty(),
                    intent.getStringExtra(EXTRA_SAVE_PASSWORD).orEmpty(),
                    onClose = ::finish,
                )
            } else {
                FillSheet(app, url, ::fill, onClose = ::finish)
            }
        }
    }

    /** Hands one login to the form. Android fills it in: the other app never talks to us. */
    private fun fill(username: String, password: String) {
        val dataset = Dataset.Builder(RemoteViews(packageName, R.layout.autofill_item))
        var filled = false
        fun put(name: String, value: String) {
            val id = intent.getParcelableExtra<AutofillId>(name) ?: return
            if (value.isEmpty()) return
            dataset.setValue(id, AutofillValue.forText(value))
            filled = true
        }
        put(EXTRA_USERNAME_ID, username)
        put(EXTRA_PASSWORD_ID, password)
        if (filled) {
            setResult(Activity.RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset.build()))
        } else {
            controller.toast("This item has nothing for this form.")
        }
        finish()
    }

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_USERNAME_ID = "username_id"
        private const val EXTRA_PASSWORD_ID = "password_id"
        private const val EXTRA_SAVE_USERNAME = "save_username"
        private const val EXTRA_SAVE_PASSWORD = "save_password"

        fun fillIntent(context: Context, form: Form<AutofillId>): Intent =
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
