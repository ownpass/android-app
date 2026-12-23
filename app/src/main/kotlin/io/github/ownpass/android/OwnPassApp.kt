package io.github.ownpass.android

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import io.github.ownpass.android.api.UrlConnectionTransport
import io.github.ownpass.android.security.BiometricUnlock
import io.github.ownpass.android.session.PreferencesDeviceStore
import io.github.ownpass.android.session.SessionManager
import io.github.ownpass.android.ui.main.AppController

class OwnPassApp : Application() {
    val controller by lazy {
        AppController(
            this,
            SessionManager(UrlConnectionTransport(), PreferencesDeviceStore(this), SystemClock::elapsedRealtime),
            BiometricUnlock(this),
        )
    }

    override fun onCreate() {
        super.onCreate()
        // The vault locks when the screen goes off (crypto-spec 8.1).
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = controller.lock()
        }
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }
}
