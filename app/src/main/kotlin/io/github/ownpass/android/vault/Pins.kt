package io.github.ownpass.android.vault

import io.github.ownpass.android.crypto.fingerprint
import io.github.ownpass.android.crypto.fromB64u

enum class PinState { NEW, PINNED, VERIFIED, CHANGED }

/** The key an account offers is not the one pinned for it. Nothing is shared with it or shown from it. */
class PinChangedException(val accountId: String, val pinned: String, val offered: String) :
    Exception("The key of this account changed.")

/** Trust on first use: the first key seen for an account is pinned, and a different one is refused until accepted. */
class Pins(private val store: PinStore) {
    private var pins = store.load()

    @Synchronized
    fun state(accountId: String, publicKey: String): PinState {
        val pin = pins[accountId] ?: return PinState.NEW

        return when {
            pin.publicKey != publicKey -> PinState.CHANGED
            pin.verified -> PinState.VERIFIED
            else -> PinState.PINNED
        }
    }

    /** Pins a key the first time it is seen. Throws when a different key is pinned already. */
    @Synchronized
    fun check(accountId: String, publicKey: String) {
        when (state(accountId, publicKey)) {
            PinState.CHANGED -> throw PinChangedException(accountId, pins.getValue(accountId).publicKey, publicKey)
            PinState.NEW -> set(accountId, Pin(publicKey, verified = false))
            else -> Unit
        }
    }

    /** The person compared the fingerprint out of band. */
    @Synchronized
    fun verify(accountId: String) {
        pins[accountId]?.let { set(accountId, it.copy(verified = true)) }
    }

    /** The person accepted a changed key. It is pinned again and has to be verified again. */
    @Synchronized
    fun accept(accountId: String, publicKey: String) = set(accountId, Pin(publicKey, verified = false))

    private fun set(accountId: String, pin: Pin) {
        pins = pins + (accountId to pin)
        store.save(pins)
    }
}

fun fingerprintOf(publicKey: String): String = fingerprint(fromB64u(publicKey))
