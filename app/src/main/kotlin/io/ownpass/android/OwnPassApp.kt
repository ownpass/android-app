package io.ownpass.android

import android.app.Application
import android.os.SystemClock
import io.ownpass.android.api.OwnPassApi
import io.ownpass.android.api.UrlConnectionTransport
import io.ownpass.android.data.PreferencesAccountStore
import io.ownpass.android.data.Vault
import io.ownpass.android.security.BiometricUnlock

class OwnPassApp : Application() {
    val vault by lazy {
        Vault(OwnPassApi(UrlConnectionTransport()), PreferencesAccountStore(this), SystemClock::elapsedRealtime)
    }
    val biometrics by lazy { BiometricUnlock(this) }
}
