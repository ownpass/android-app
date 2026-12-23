package io.github.ownpass.android.session

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.api.HttpTransport
import io.github.ownpass.android.api.normalizeServerUrl
import io.github.ownpass.android.crypto.deriveRoot
import java.io.IOException

enum class SessionState { LOGGED_OUT, LOCKED, UNLOCKED }

/**
 * The one session of the app: log in, lock, unlock and log out. Tokens and keys live in memory only, so a killed
 * process means logging in again.
 *
 * Calls that reach the network block, so run them off the main thread. [lock] and [onReturn] never wait for them.
 */
class SessionManager(
    private val transport: HttpTransport,
    private val devices: DeviceStore,
    private val clock: () -> Long,
) {
    private val guard = Any()

    /** Goes up on every lock and logout, so that a slow login or unlock cannot undo one. */
    private var epoch = 0
    private var api: ApiClient? = null
    private var account: Account? = null
    private var flow: LoginFlow? = null
    private var leftAt: Long? = null

    /** How long the app may be away before it locks. crypto-spec 8.1: one minute, and people can shorten it. */
    @Volatile
    var lockAfterMillis = LOCK_AFTER_MILLIS

    @Volatile
    var unlocked: Unlocked? = null
        private set

    val state: SessionState
        get() = synchronized(guard) {
            when {
                unlocked != null -> SessionState.UNLOCKED
                account != null -> SessionState.LOCKED
                else -> SessionState.LOGGED_OUT
            }
        }

    /** The client of the signed in server, for the vault. */
    val client: ApiClient? get() = synchronized(guard) { api.takeIf { account != null } }

    /** The account of the session, also while it is locked. */
    val accountId: String? get() = synchronized(guard) { account?.id }

    val lastLogin: LastLogin? get() = devices.lastLogin()

    fun login(server: String, email: String, password: String): LoginStep {
        val client = ApiClient(transport, normalizeServerUrl(server))
        val started = LoginFlow(client, devices, email)
        val at = synchronized(guard) {
            clear()
            api = client
            flow = started
            epoch
        }
        client.onSessionLost = { synchronized(guard) { if (api === client) clear() } }
        devices.saveLastLogin(LastLogin(client.server, email.trim().lowercase()))

        return step(at) { started.begin(password) }
    }

    fun registerDevice(name: String): LoginStep = continueLogin { it.registerDevice(name) }

    fun resendCode(deviceId: String) = currentFlow().first.resendCode(deviceId)

    fun activate(deviceId: String, code: String): LoginStep = continueLogin { it.activate(deviceId, code) }

    fun verifyMfa(code: String): LoginStep = continueLogin { it.verifyMfa(code) }

    /** Checks the password on the phone, against the wrapped keys: a wrong one simply fails to decrypt them. */
    fun unlock(password: String) = reopen { keys, owner ->
        val kek = deriveRoot(password, keys.kdf).kek
        try {
            openKeys(kek, keys, owner)
        } finally {
            kek.fill(0)
        }
    }

    /** Unlocks with the copy of the vault key that biometrics protect. It fails once the vault key was replaced. */
    fun unlockWithVaultKey(vaultKey: ByteArray) = reopen { keys, owner -> openWithVaultKey(vaultKey, keys, owner) }

    /** Reading the keys also proves that the session still exists. */
    private fun reopen(open: (AccountKeys, Account) -> Unlocked) {
        val (client, owner, at) = synchronized(guard) {
            Triple(checkNotNull(api) { "Log in again." }, checkNotNull(account) { "Log in again." }, epoch)
        }
        val opened = open(AccountKeys.from(client.json("GET", "/v1/account/keys")), owner)
        synchronized(guard) { if (epoch == at) unlocked = opened }
    }

    fun lock() = synchronized(guard) {
        epoch++
        unlocked = null
    }

    /** Forgets the session here even when the server cannot be told. */
    fun logout() {
        val client = synchronized(guard) { client.also { clear() } } ?: return
        try {
            client.send("POST", "/v1/auth/logout")
        } catch (e: IOException) {
            // The access token expires by itself.
        } finally {
            client.setSession(null)
        }
    }

    /** Call when the app leaves the screen. */
    fun onLeave() = synchronized(guard) { leftAt = clock() }

    /** Call when the app returns: locks it when it was away too long. */
    fun onReturn() = synchronized(guard) {
        val left = leftAt
        leftAt = null
        if (left != null && clock() - left >= lockAfterMillis) lock()
    }

    private fun continueLogin(next: (LoginFlow) -> LoginStep): LoginStep {
        val (current, at) = currentFlow()

        return step(at) { next(current) }
    }

    private fun currentFlow() = synchronized(guard) { checkNotNull(flow) { "Log in again." } to epoch }

    private fun step(at: Int, run: () -> LoginStep): LoginStep {
        val result = run()
        if (result is LoginStep.Done) {
            synchronized(guard) {
                check(epoch == at) { "Log in again." }
                unlocked = result.unlocked
                account = result.unlocked.account
                flow = null
                leftAt = null
            }
        }

        return result
    }

    /** Only call while holding [guard]. */
    private fun clear() {
        epoch++
        unlocked = null
        account = null
        flow = null
        api = null
        leftAt = null
    }

    companion object {
        const val LOCK_AFTER_MILLIS = 60 * 1000L
    }
}
