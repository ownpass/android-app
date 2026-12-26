package io.github.ownpass.android.ui

import android.content.Intent
import android.content.pm.ActivityInfo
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import io.github.ownpass.android.OwnPassApp
import io.github.ownpass.android.session.SessionState
import io.github.ownpass.android.ui.main.AppController
import io.github.ownpass.android.ui.main.Centered
import io.github.ownpass.android.ui.main.EditItem
import io.github.ownpass.android.ui.main.FolderEdit
import io.github.ownpass.android.ui.main.GeneratorPage
import io.github.ownpass.android.ui.main.ItemDetail
import io.github.ownpass.android.ui.main.LoginForm
import io.github.ownpass.android.ui.main.LocalTwoPane
import io.github.ownpass.android.ui.main.LoginStepForm
import io.github.ownpass.android.ui.main.NewItemList
import io.github.ownpass.android.ui.main.NoSelection
import io.github.ownpass.android.ui.main.Route
import io.github.ownpass.android.ui.main.SettingsPage
import io.github.ownpass.android.ui.main.ShareItem
import io.github.ownpass.android.ui.main.TabletScreen
import io.github.ownpass.android.ui.main.UnlockForm
import io.github.ownpass.android.ui.main.VaultList
import io.github.ownpass.android.ui.main.isTwoPane

class MainActivity : ComponentActivity() {
    private val controller get() = (application as OwnPassApp).controller

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark status and navigation bar icons on the light screens.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        // Phones stay upright. Tablets and unfolded foldables turn with the device.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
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
        // The width of the window decides the layout, so split screen on a tablet gets the phone screens.
        BoxWithConstraints {
            val width = maxWidth
            val twoPane = isTwoPane(width)

            CompositionLocalProvider(LocalTwoPane provides twoPane) {
                when (app.state) {
                    SessionState.LOGGED_OUT -> Centered {
                        val step = app.step
                        if (step == null) {
                            LoginForm(app, ::browse)
                        } else {
                            BackHandler(onBack = app::cancelLogin)
                            LoginStepForm(app, step, Build.MODEL)
                        }
                    }

                    SessionState.LOCKED -> Centered { UnlockForm(app) }

                    SessionState.UNLOCKED -> {
                        BackHandler(enabled = app.routes.size > 1, onBack = app::back)
                        if (twoPane) {
                            TabletScreen(app, width) { Destination(app, app.routes.last()) }
                        } else {
                            Destination(app, app.routes.last())
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Destination(app: AppController, route: Route) {
        key(route) {
            when (route) {
                Route.VaultList -> if (LocalTwoPane.current) NoSelection() else VaultList(app)
                Route.Generator -> GeneratorPage(app)
                Route.Settings -> SettingsPage(app) { app.lastLogin?.let { browse(it.server) } }
                is Route.Detail -> ItemDetail(app, route.id)
                Route.NewItem -> NewItemList(app)
                is Route.Edit -> EditItem(app, route)
                is Route.Share -> ShareItem(app, route.id)
                is Route.EditFolder -> FolderEdit(app, route)
                is Route.GenerateFor -> GeneratorPage(app) { password ->
                    route.edit.values[route.field] = password
                    app.back()
                }
            }
        }
    }
}
