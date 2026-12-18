package io.ownpass.android.data

import android.content.Context

/** What is remembered between launches. No password, token or vault content. */
data class Account(
    val server: String,
    val username: String,
    val deviceId: String? = null,
    val deviceActivated: Boolean = false,
)

interface AccountStore {
    fun load(): Account?
    fun save(account: Account)
    fun clear()
}

class PreferencesAccountStore(context: Context) : AccountStore {
    private val preferences = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    override fun load(): Account? {
        val server = preferences.getString("server", null) ?: return null
        val username = preferences.getString("username", null) ?: return null

        return Account(
            server,
            username,
            preferences.getString("device_id", null),
            preferences.getBoolean("device_activated", false),
        )
    }

    override fun save(account: Account) {
        preferences.edit()
            .putString("server", account.server)
            .putString("username", account.username)
            .putString("device_id", account.deviceId)
            .putBoolean("device_activated", account.deviceActivated)
            .apply()
    }

    override fun clear() {
        preferences.edit().clear().apply()
    }
}
