package io.github.ownpass.android.ui

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import io.github.ownpass.android.OwnPassApp
import io.github.ownpass.android.session.SessionState
import io.github.ownpass.android.ui.main.AppController
import io.github.ownpass.android.ui.main.EditItem
import io.github.ownpass.android.ui.main.GeneratorPage
import io.github.ownpass.android.ui.main.ItemDetail
import io.github.ownpass.android.ui.main.LoginForm
import io.github.ownpass.android.ui.main.LoginStepForm
import io.github.ownpass.android.ui.main.NewItemList
import io.github.ownpass.android.ui.main.Route
import io.github.ownpass.android.ui.main.SettingsPage
import io.github.ownpass.android.ui.main.ShareItem
import io.github.ownpass.android.ui.main.UnlockForm
import io.github.ownpass.android.ui.main.VaultList

class MainActivity : ComponentActivity() {
    private val controller get() = (application as OwnPassApp).controller

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark status and navigation bar icons on the light screens.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        protect()
        setContent {
            // No screenshots, screen recording or recents thumbnail of passwords, unless the person allows them.
            LaunchedEffect(controller.settings.blockScreenshots) { protect() }
            OwnPassTheme { Screen(controller) }
        }
    }

    private fun protect() {
        if (controller.settings.blockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStart() {
        super.onStart()
        controller.onReturn()
    }

    override fun onStop() {
        super.onStop()
        // A rotation is not leaving the app.
        if (!isChangingConfigurations) controller.onLeave()
    }

    private fun browse(address: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
        } catch (e: android.content.ActivityNotFoundException) {
            controller.toast("No app can open this address.")
        }
    }

    @Composable
    private fun Screen(app: AppController) {
        when (app.state) {
            SessionState.LOGGED_OUT -> {
                val step = app.step
                if (step == null) {
                    LoginForm(app, ::browse)
                } else {
                    BackHandler(onBack = app::cancelLogin)
                    LoginStepForm(app, step, Build.MODEL)
                }
            }

            SessionState.LOCKED -> UnlockForm(app)

            SessionState.UNLOCKED -> {
                val route = app.routes.last()
                BackHandler(enabled = app.routes.size > 1, onBack = app::back)
                key(route) {
                    when (route) {
                        Route.VaultList -> VaultList(app)
                        Route.Generator -> GeneratorPage(app)
                        Route.Settings -> SettingsPage(app) { app.lastLogin?.let { browse(it.server) } }
                        is Route.Detail -> ItemDetail(app, route.id)
                        Route.NewItem -> NewItemList(app)
                        is Route.Edit -> EditItem(app, route)
                        is Route.Share -> ShareItem(app, route.id)
                        is Route.GenerateFor -> GeneratorPage(app) { password ->
                            route.edit.values[route.field] = password
                            app.back()
                        }
                    }
                }
            }
        }
    }
}
