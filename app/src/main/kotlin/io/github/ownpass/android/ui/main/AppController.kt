package io.github.ownpass.android.ui.main

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.view.autofill.AutofillManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ownpass.android.autofill.Browser
import io.github.ownpass.android.autofill.browsersToSwitch
import io.github.ownpass.android.security.BiometricUnlock
import io.github.ownpass.android.domain.SiteIcons
import io.github.ownpass.android.session.LoginStep
import io.github.ownpass.android.session.SessionManager
import io.github.ownpass.android.session.SessionState
import io.github.ownpass.android.vault.Folders
import io.github.ownpass.android.vault.Item
import io.github.ownpass.android.vault.Pins
import io.github.ownpass.android.vault.PreferencesPinStore
import io.github.ownpass.android.vault.PreferencesSeenStore
import io.github.ownpass.android.vault.Sharing
import io.github.ownpass.android.vault.SyncReport
import io.github.ownpass.android.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException

sealed interface Route {
    data object VaultList : Route
    data object Generator : Route
    data object Settings : Route
    data class Detail(val id: String) : Route
    data object NewItem : Route
    data class Share(val id: String) : Route

    /** What the person typed lives here, so it survives a rotation. [id] is null for a new item. */
    class Edit(val id: String?, val type: String, title: String, values: Map<String, String>) : Route {
        var title by mutableStateOf(title)
        val values = mutableStateMapOf<String, String>().apply { putAll(values) }

        private val startTitle = title
        private val startValues = values.filterValues { it.isNotEmpty() }

        /** Whether leaving now would lose something that was typed. */
        val changed get() = title != startTitle || values.filterValues { it.isNotEmpty() } != startValues

        /** The item as it was when editing started. */
        var original: Item? = null

        /** Where a new item goes. */
        var folder by mutableStateOf<String?>(null)
    }

    /** Making a folder ([id] is null), or renaming, moving and deleting one. */
    class EditFolder(val id: String?, name: String, parent: String?) : Route {
        var name by mutableStateOf(name)
        var parent by mutableStateOf(parent)
    }

    /** The generator, opened to fill one field of an edit. */
    class GenerateFor(val edit: Edit, val field: String) : Route
}

/** What the person chose on the settings screen. */
class AppSettings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var lockAfterSeconds by mutableIntStateOf(preferences.getInt("lockAfter", 60))
        private set
    var clipboardSeconds by mutableIntStateOf(preferences.getInt("clipboard", 30))
        private set
    var blockScreenshots by mutableStateOf(preferences.getBoolean("blockScreenshots", true))
        private set

    fun lockAfter(seconds: Int) {
        lockAfterSeconds = seconds
        preferences.edit().putInt("lockAfter", seconds).apply()
    }

    fun clipboardAfter(seconds: Int) {
        clipboardSeconds = seconds
        preferences.edit().putInt("clipboard", seconds).apply()
    }

    fun screenshots(blocked: Boolean) {
        blockScreenshots = blocked
        preferences.edit().putBoolean("blockScreenshots", blocked).apply()
    }
}

/**
 * The state behind the screens. It outlives the activity, and everything that belongs to an unlocked vault is dropped
 * as soon as the session locks. Only call it from the main thread.
 */
class AppController(
    private val context: Context,
    private val manager: SessionManager,
    private val biometrics: BiometricUnlock,
) {
    val settings = AppSettings(context)
    private val scope = MainScope()
    private val main = Handler(Looper.getMainLooper())

    /** The session and the vault are not observable, so this is bumped when they may have changed. */
    private var revision by mutableIntStateOf(0)

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var step by mutableStateOf<LoginStep?>(null)
        private set

    val routes = mutableStateListOf<Route>(Route.VaultList)
    var query by mutableStateOf("")
    var typeFilter by mutableStateOf<String?>(null)
    /** The folder on screen, null when the list is not one folder. */
    var folderFilter by mutableStateOf<String?>(null)
    var foldersFailed by mutableStateOf(false)
        private set
    var report by mutableStateOf<SyncReport?>(null)
        private set
    var syncedAt by mutableStateOf<Long?>(null)
        private set

    /** The person tapped "Lock": do not ask for their finger straight away. */
    var lockedByHand = false
        private set

    /** Looked at again on every return, as it is changed in the settings of Android. */
    var autofillOn by mutableStateOf(false)
        private set

    /** Whether this account can be unlocked with biometrics on this phone. */
    val biometricOn: Boolean
        get() = revision.let { manager.accountId?.let(biometrics::isEnabledFor) == true }

    /** Whether that unlock takes the pattern, PIN or password of the phone too. */
    val screenLockOn: Boolean
        get() = biometricOn && biometrics.allowsScreenLock

    /** Installed browsers that still use their own autofill, while OwnPass is the service of Android. */
    var browsersToSwitch by mutableStateOf(emptyList<Browser>())
        private set

    private var openVault: Vault? = null
    private var openSharing: Sharing? = null
    private var openFolders: Folders? = null

    /** Lives as long as the open vault. */
    var icons: SiteIcons? = null
        private set

    init {
        manager.lockAfterMillis = settings.lockAfterSeconds * 1000L
    }

    val state: SessionState
        get() = revision.let { manager.state }
    val vault: Vault?
        get() = revision.let { openVault }
    val sharing: Sharing?
        get() = revision.let { openSharing }
    val folders: Folders?
        get() = revision.let { openFolders }
    val account get() = revision.let { manager.unlocked?.account }
    val lastLogin get() = manager.lastLogin

    fun go(route: Route) {
        message = null
        routes.add(route)
    }

    fun back() {
        message = null
        if (routes.size > 1) routes.removeAt(routes.lastIndex)
    }

    fun tab(route: Route) {
        message = null
        routes.clear()
        routes.add(route)
    }

    /** Shows an item next to the list, in place of whatever was there. */
    fun select(id: String) {
        tab(Route.VaultList)
        routes.add(Route.Detail(id))
    }

    /** Runs a call that blocks. One at a time; the error message of a failure is shown. */
    fun run(action: () -> Unit, onSuccess: () -> Unit = {}) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                onSuccess()
            } catch (e: Exception) {
                message = e.message ?: "Something went wrong."
            } finally {
                busy = false
                changed()
            }
        }
    }

    /** Looks at the session again, and forgets everything of the vault when it is not unlocked any more. */
    fun changed() {
        if (manager.state != SessionState.UNLOCKED) {
            openVault = null
            openSharing = null
            openFolders = null
            folderFilter = null
            foldersFailed = false
            icons = null
            report = null
            syncedAt = null
            query = ""
            typeFilter = null
            routes.clear()
            routes.add(Route.VaultList)
        }
        revision++
    }

    fun login(server: String, email: String, password: String) {
        var next: LoginStep? = null
        run({ next = manager.login(server, email, password) }) { advance(next) }
    }

    fun registerDevice(name: String) {
        var next: LoginStep? = null
        run({ next = manager.registerDevice(name) }) { advance(next) }
    }

    fun activate(deviceId: String, code: String) {
        var next: LoginStep? = null
        run({ next = manager.activate(deviceId, code) }) { advance(next) }
    }

    fun verifyMfa(code: String) {
        var next: LoginStep? = null
        run({ next = manager.verifyMfa(code) }) { advance(next) }
    }

    fun resendCode(deviceId: String) = run({ manager.resendCode(deviceId) }) { toast("We sent a new code.") }

    fun cancelLogin() {
        step = null
        message = null
    }

    private fun advance(next: LoginStep?) {
        step = next.takeUnless { it is LoginStep.Done }
        if (next is LoginStep.Done) open()
    }

    fun unlock(password: String) = run({ manager.unlock(password) }) { open() }

    /** The lock button. */
    fun lockNow() {
        lockedByHand = true
        lock()
    }

    fun lock() {
        manager.lock()
        message = null
        changed()
    }

    fun logout() {
        step = null
        message = null
        // Lock first: the screen changes at once, and the server is told in the background.
        manager.lock()
        biometrics.disable()
        changed()
        // Not through run(): logging out must not be skipped because something else is busy.
        scope.launch {
            withContext(Dispatchers.IO) { manager.logout() }
            changed()
        }
    }

    fun onLeave() = manager.onLeave()

    fun onReturn() {
        manager.onReturn()
        refreshAutofill()
        changed()
        if (openVault != null) sync()
    }

    fun turnOnBiometrics(activity: Activity, screenLock: Boolean = false) {
        val unlocked = manager.unlocked ?: return
        message = null
        biometrics.enable(activity, unlocked.account.id, unlocked.vaultKey, screenLock) {
            message = it
            changed()
        }
    }

    fun turnOffBiometrics() {
        biometrics.disable()
        changed()
    }

    fun unlockWithBiometrics(activity: Activity) {
        val id = manager.accountId ?: return
        message = null
        biometrics.unlock(activity, id, { message = it; changed() }) { key ->
            run({
                try {
                    manager.unlockWithVaultKey(key)
                } catch (e: GeneralSecurityException) {
                    // The vault key was rotated: this copy is of no use any more.
                    biometrics.disable()
                    error("Enter your password. Quick unlock has to be turned on again.")
                }
            }) { open() }
        }
    }

    fun refreshAutofill() {
        autofillOn = context.getSystemService(AutofillManager::class.java)?.hasEnabledAutofillServices() == true
        scope.launch {
            browsersToSwitch = if (autofillOn) withContext(Dispatchers.IO) { browsersToSwitch(context) } else emptyList()
        }
    }

    fun setLockAfter(seconds: Int) {
        settings.lockAfter(seconds)
        manager.lockAfterMillis = seconds * 1000L
    }

    /** Builds the vault of a session that was just unlocked, and reads it. */
    private fun open() {
        val unlocked = manager.unlocked ?: return
        val api = manager.client ?: return
        val id = unlocked.account.id
        lockedByHand = false
        biometrics.keepOnlyFor(id)
        val vault = Vault(api, unlocked, PreferencesSeenStore(context, id), Pins(PreferencesPinStore(context, id)))
        openVault = vault
        openSharing = Sharing(api, vault, unlocked)
        openFolders = Folders(api, unlocked)
        icons = SiteIcons(api)
        revision++
        // The login call is still finishing when this runs, so sync on the next turn of the main loop.
        main.post { sync() }
    }

    fun sync() {
        val vault = openVault ?: return
        val sharing = openSharing ?: return
        val folders = openFolders ?: return
        var result: SyncReport? = null
        run({
            vault.loadTypes()
            sharing.loadDirectory()
            result = vault.sync()
            // Without them the vault is still usable, as one flat list.
            foldersFailed = runCatching { folders.load() }.isFailure
        }) {
            if (openVault === vault) {
                report = result
                syncedAt = System.currentTimeMillis()
            }
        }
    }

    /** The person accepted the changed key of an owner. */
    fun acceptKey(accountId: String) {
        val vault = openVault ?: return
        val changed = vault.blocked[accountId] ?: return
        var result: SyncReport? = null
        run({
            vault.pins.accept(accountId, changed.offered)
            result = vault.resync()
        }) { report = result }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    /** Copies a value. A secret is hidden from the clipboard preview and removed again after a while. */
    fun copy(label: String, value: String, secret: Boolean) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText(CLIP_LABEL, value)
        if (secret) {
            clip.description.extras = PersistableBundle().apply {
                // The key is ignored before Android 13.
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        clipboard.setPrimaryClip(clip)
        toast("$label copied")
        main.removeCallbacksAndMessages(CLIP_LABEL)
        if (!secret) return
        main.postAtTime({ clearClipboard(clipboard) }, CLIP_LABEL, android.os.SystemClock.uptimeMillis() + settings.clipboardSeconds * 1000L)
    }

    private fun clearClipboard(clipboard: ClipboardManager) {
        // In the background the description cannot be read. Then clear: the secret matters more.
        val description: ClipDescription? = clipboard.primaryClipDescription
        if (description == null || description.label?.toString() == CLIP_LABEL) clipboard.clearPrimaryClip()
    }

    private companion object {
        const val CLIP_LABEL = "OwnPass"
    }
}
