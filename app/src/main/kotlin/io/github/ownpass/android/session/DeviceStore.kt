package io.github.ownpass.android.session

import android.content.Context

/** The proof that this phone is a known device of an account. */
data class KnownDevice(val id: String, val token: String)

/** What the login screen starts with. */
data class LastLogin(val server: String, val email: String)

/** What is remembered between launches. No password, key, session token or vault content. */
interface DeviceStore {
    fun device(server: String, email: String): KnownDevice?
    fun saveDevice(server: String, email: String, device: KnownDevice)
    fun lastLogin(): LastLogin?
    fun saveLastLogin(login: LastLogin)
}

class PreferencesDeviceStore(context: Context) : DeviceStore {
    private val preferences = context.getSharedPreferences("devices", Context.MODE_PRIVATE)

    override fun device(server: String, email: String): KnownDevice? {
        val key = key(server, email)
        val id = preferences.getString("$key.id", null) ?: return null
        val token = preferences.getString("$key.token", null) ?: return null

        return KnownDevice(id, token)
    }

    override fun saveDevice(server: String, email: String, device: KnownDevice) {
        val key = key(server, email)
        preferences.edit().putString("$key.id", device.id).putString("$key.token", device.token).apply()
    }

    override fun lastLogin(): LastLogin? {
        val server = preferences.getString("server", null) ?: return null
        val email = preferences.getString("email", null) ?: return null

        return LastLogin(server, email)
    }

    override fun saveLastLogin(login: LastLogin) {
        preferences.edit().putString("server", login.server).putString("email", login.email).apply()
    }

    private fun key(server: String, email: String) = "device $server $email"
}
