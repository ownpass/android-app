package io.ownpass.android.data

import io.ownpass.android.api.ApiException
import io.ownpass.android.api.OwnPassApi
import io.ownpass.android.api.StoredCredential
import io.ownpass.android.crypto.VaultCrypto
import org.json.JSONException
import org.json.JSONObject

data class Credential(
    val id: String,
    val url: String,
    val title: String,
    val identity: String,
    val secret: String,
)

enum class Step { LOGIN, REGISTER_DEVICE, ACTIVATE_DEVICE, UNLOCKED }

/**
 * The signed in session. The password and the decrypted entries live only in memory.
 * Calls block on the network, so run them off the main thread.
 */
class Vault(
    private val api: OwnPassApi,
    private val store: AccountStore,
    private val clock: () -> Long,
) {
    private var password: String? = null
    private var token: String? = null
    private var leftAt: Long? = null

    @Volatile
    var credentials: List<Credential> = emptyList()
        private set

    /** Number of entries that this password cannot decrypt. */
    @Volatile
    var unreadable = 0
        private set

    val account: Account? get() = store.load()

    val step: Step
        get() {
            val account = store.load()

            return when {
                token == null || account == null -> Step.LOGIN
                account.deviceId == null -> Step.REGISTER_DEVICE
                !account.deviceActivated -> Step.ACTIVATE_DEVICE
                else -> Step.UNLOCKED
            }
        }

    @Synchronized
    fun login(server: String, username: String, password: String) {
        val known = store.load()
        val entered = OwnPassApi.normalizeUrl(server)
        val resolved = if (entered == known?.server) entered else api.resolveServer(entered)
        val newToken = api.login(resolved, username.trim(), password)

        // A device belongs to one account on one server.
        if (known == null || known.server != resolved || known.username != username.trim()) {
            store.save(Account(resolved, username.trim()))
        }
        this.password = password
        this.token = newToken
        leftAt = null

        if (step == Step.UNLOCKED) refresh()
    }

    @Synchronized
    fun registerDevice(name: String) {
        val account = requireAccount()
        val id = authorized { api.registerDevice(account.server, it, name, "OwnPass for Android") }
        store.save(account.copy(deviceId = id, deviceActivated = false))
    }

    @Synchronized
    fun activateDevice(code: String) {
        val account = requireAccount()
        authorized { api.activateDevice(account.server, it, code.trim()) }
        store.save(account.copy(deviceActivated = true))
        refresh()
    }

    @Synchronized
    fun forgetDevice() {
        store.save(requireAccount().copy(deviceId = null, deviceActivated = false))
        credentials = emptyList()
    }

    @Synchronized
    fun refresh() {
        val account = requireAccount()
        val key = password ?: return
        val stored = authorized { api.credentials(account.server, it, requireNotNull(account.deviceId)) }
        val readable = stored.mapNotNull { decrypt(key, it) }
        unreadable = stored.size - readable.size
        credentials = readable.sortedBy { it.url.lowercase() }
    }

    @Synchronized
    fun add(url: String, title: String, identity: String, secret: String) {
        val account = requireAccount()
        val key = checkNotNull(password) { "The vault is locked." }
        val plain = JSONObject().put("identity", identity).put("credential", secret).toString()
        val stored = authorized {
            api.createCredential(
                account.server, it, requireNotNull(account.deviceId), url, title,
                VaultCrypto.encrypt(key, plain),
            )
        }
        credentials = (credentials + Credential(stored.id, url, title, identity, secret))
            .sortedBy { it.url.lowercase() }
    }

    @Synchronized
    fun delete(id: String) {
        val account = requireAccount()
        authorized { api.deleteCredential(account.server, it, requireNotNull(account.deviceId), id) }
        credentials = credentials.filterNot { it.id == id }
    }

    @Synchronized
    fun lock() {
        password = null
        token = null
        credentials = emptyList()
        unreadable = 0
    }

    @Synchronized
    fun signOut() {
        lock()
        store.clear()
    }

    /** Call when the app leaves the screen. */
    fun onLeave() {
        leftAt = clock()
    }

    /** Call when the app returns: locks it when it was away too long. */
    fun onReturn() {
        val left = leftAt ?: return
        leftAt = null
        if (clock() - left >= LOCK_AFTER_MILLIS) lock()
    }

    private fun decrypt(key: String, stored: StoredCredential): Credential? {
        val plain = VaultCrypto.decrypt(key, stored.encrypted) ?: return null

        return try {
            val json = JSONObject(plain)
            Credential(stored.id, stored.url, stored.title, json.getString("identity"), json.getString("credential"))
        } catch (e: JSONException) {
            null
        }
    }

    /** Access tokens last an hour, so log in again once when one is rejected. */
    private fun <T> authorized(call: (String) -> T): T {
        val current = checkNotNull(token) { "The vault is locked." }

        return try {
            call(current)
        } catch (e: ApiException) {
            if (e.status != 401) throw e
            val account = requireAccount()
            val renewed = api.login(account.server, account.username, checkNotNull(password))
            token = renewed
            call(renewed)
        }
    }

    private fun requireAccount() = checkNotNull(store.load()) { "Not signed in." }

    companion object {
        const val LOCK_AFTER_MILLIS = 5 * 60 * 1000L
    }
}
