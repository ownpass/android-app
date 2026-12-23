package io.github.ownpass.android.session

import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.api.Auth
import io.github.ownpass.android.api.CLIENT_ID
import io.github.ownpass.android.api.Tokens
import io.github.ownpass.android.crypto.deriveRoot
import io.github.ownpass.android.crypto.toB64u
import org.json.JSONObject

/** What the login needs next. */
sealed interface LoginStep {
    /** The server does not accept this phone. [knownDeviceId] is set when it was registered before. */
    data class Device(val knownDeviceId: String?) : LoginStep

    /** A code was mailed to activate the device. */
    data class Code(val deviceId: String) : LoginStep

    data object Mfa : LoginStep

    data class Done(val unlocked: Unlocked) : LoginStep
}

/**
 * The login of crypto-spec 5.3 as a small state machine: password, then device, then second factor. The key
 * encryption key stays in this object until the server has released the wrapped keys.
 */
class LoginFlow(private val api: ApiClient, private val devices: DeviceStore, email: String) {
    private val email = email.trim().lowercase()
    private var kek: ByteArray? = null
    private var deviceId: String? = null

    fun begin(password: String): LoginStep {
        val answer = api.json("GET", "/v1/auth/prelogin", auth = Auth.NONE, query = mapOf("email" to email))
        // Deriving validates the settings first.
        val keys = deriveRoot(password, kdfFrom(answer.getJSONObject("kdf")))
        kek = keys.kek

        val known = devices.device(api.server, email)
        val body = JSONObject()
            .put("email", email)
            .put("authKey", keys.authKey.toB64u())
            .put("client", CLIENT_ID)
        if (known != null) body.put("deviceToken", known.token)
        keys.authKey.fill(0)
        deviceId = known?.id

        return next(api.json("POST", "/v1/auth/login", body, Auth.NONE))
    }

    /** A new device: the server mails a code and gives the token that proves it is this device. */
    fun registerDevice(name: String): LoginStep {
        val made = api.json("POST", "/v1/devices", JSONObject().put("name", name.trim()), Auth.PENDING)
        val device = KnownDevice(made.getJSONObject("device").getString("id"), made.getString("deviceToken"))
        devices.saveDevice(api.server, email, device)
        deviceId = device.id

        return LoginStep.Code(device.id)
    }

    fun resendCode(deviceId: String) {
        api.send("POST", "/v1/devices/$deviceId/code", auth = Auth.PENDING)
    }

    fun activate(deviceId: String, code: String): LoginStep {
        val body = JSONObject().put("code", code.trim())

        return next(api.json("POST", "/v1/devices/$deviceId/activate", body, Auth.PENDING))
    }

    fun verifyMfa(code: String): LoginStep =
        next(api.json("POST", "/v1/auth/mfa", JSONObject().put("code", code.trim()), Auth.PENDING))

    private fun next(result: JSONObject): LoginStep = when (val status = result.getString("status")) {
        "device_required" -> {
            api.setPending(result.getString("pendingToken"))
            LoginStep.Device(deviceId)
        }

        "mfa_required" -> {
            api.setPending(result.getString("pendingToken"))
            LoginStep.Mfa
        }

        "authenticated" -> {
            val wrapping = checkNotNull(kek) { "Log in again." }
            val unlocked = openKeys(
                wrapping,
                AccountKeys.from(result.getJSONObject("keys")),
                Account.from(result.getJSONObject("account")),
            )
            api.setSession(Tokens.from(result.getJSONObject("session")))
            wrapping.fill(0)
            kek = null
            LoginStep.Done(unlocked)
        }

        else -> error("Unknown login status: $status")
    }
}
