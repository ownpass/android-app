package io.github.ownpass.android.session

import io.github.ownpass.android.FakeTransport
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LoginTest {
    private fun manager(transport: FakeTransport, store: DeviceStore = MemoryDeviceStore()) =
        SessionManager(transport, store) { 0 }

    private fun SessionManager.logIn() = login("s.test", " Ann@Example.com ", Fixtures.PASSWORD)

    @Test
    fun unlocksOnAKnownDevice() {
        val transport = FakeTransport(Fixtures.prelogin(), Fixtures.authenticated())
        val manager = manager(transport, MemoryDeviceStore(KnownDevice("device-1", "device-token")))

        val step = manager.logIn()

        val sent = JSONObject(transport.requests[1].body!!)
        assertEquals("ann@example.com", sent.getString("email"))
        assertEquals("android-app", sent.getString("client"))
        assertEquals("device-token", sent.getString("deviceToken"))
        assertEquals(Fixtures.ID, (step as LoginStep.Done).unlocked.account.id)
        assertEquals(SessionState.UNLOCKED, manager.state)
    }

    @Test
    fun registersAndActivatesANewDevice() {
        val transport = FakeTransport(
            Fixtures.prelogin(), Fixtures.pending("device_required"), Fixtures.registered(), Fixtures.authenticated(),
        )
        val store = MemoryDeviceStore()
        val manager = manager(transport, store)
        manager.logIn()
        manager.registerDevice("Phone")

        manager.activate("device-1", " 123456 ")

        assertEquals(KnownDevice("device-1", "device-token"), store.device("https://s.test", "ann@example.com"))
        assertEquals("Bearer pending-token", transport.requests[3].headers["Authorization"])
        assertEquals("123456", JSONObject(transport.requests[3].body!!).getString("code"))
        assertEquals(SessionState.UNLOCKED, manager.state)
    }

    @Test
    fun asksForTheSecondFactor() {
        val transport = FakeTransport(Fixtures.prelogin(), Fixtures.pending("mfa_required"), Fixtures.authenticated())
        val manager = manager(transport)
        val first = manager.logIn()

        manager.verifyMfa("123456")

        assertEquals(LoginStep.Mfa, first)
        assertEquals(SessionState.UNLOCKED, manager.state)
    }

    @Test
    fun refusesWeakenedKeyDerivationBeforeSendingAnything() {
        val weak = """{"kdf":{"version":1,"algorithm":"argon2id","memoryKiB":8,"iterations":1,"parallelism":1,
            "salt":"000102030405060708090a0b0c0d0e0f"}}"""
        val transport = FakeTransport(io.github.ownpass.android.ok(weak))
        val manager = manager(transport)

        assertThrows(IllegalArgumentException::class.java) { manager.logIn() }

        assertEquals(1, transport.requests.size)
    }

    @Test
    fun refusesAPublicKeyThatIsNotTheAccounts() {
        val transport = FakeTransport(Fixtures.prelogin(), Fixtures.authenticated("A".repeat(43)))
        val manager = manager(transport)

        assertThrows(IllegalStateException::class.java) { manager.logIn() }

        assertEquals(SessionState.LOGGED_OUT, manager.state)
    }
}
