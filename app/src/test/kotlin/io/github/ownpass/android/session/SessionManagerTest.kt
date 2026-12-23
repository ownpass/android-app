package io.github.ownpass.android.session

import io.github.ownpass.android.FakeTransport
import io.github.ownpass.android.api.HttpResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException

class SessionManagerTest {
    private var now = 0L

    private fun loggedIn(vararg then: HttpResponse): SessionManager {
        val transport = FakeTransport(Fixtures.prelogin(), Fixtures.authenticated(), *then)
        val manager = SessionManager(transport, MemoryDeviceStore()) { now }
        manager.login("s.test", "ann@example.com", Fixtures.PASSWORD)

        return manager
    }

    @Test
    fun locksAfterOneMinuteAway() {
        val manager = loggedIn()
        manager.onLeave()
        now = SessionManager.LOCK_AFTER_MILLIS

        manager.onReturn()

        assertEquals(SessionState.LOCKED, manager.state)
        assertNull(manager.unlocked)
    }

    @Test
    fun staysUnlockedAfterAShortAbsence() {
        val manager = loggedIn()
        manager.onLeave()
        now = SessionManager.LOCK_AFTER_MILLIS - 1

        manager.onReturn()

        assertEquals(SessionState.UNLOCKED, manager.state)
    }

    @Test
    fun unlocksWithThePassword() {
        val manager = loggedIn(Fixtures.keysAnswer())
        manager.lock()

        manager.unlock(Fixtures.PASSWORD)

        assertEquals(SessionState.UNLOCKED, manager.state)
    }

    @Test
    fun staysLockedWithAWrongPassword() {
        val manager = loggedIn(Fixtures.keysAnswer())
        manager.lock()

        assertThrows(WrongPasswordException::class.java) { manager.unlock("wrong") }

        assertEquals(SessionState.LOCKED, manager.state)
    }

    @Test
    fun unlocksWithTheVaultKey() {
        val manager = loggedIn(Fixtures.keysAnswer())
        manager.lock()

        manager.unlockWithVaultKey(Fixtures.vaultKey)

        assertEquals(SessionState.UNLOCKED, manager.state)
    }

    @Test
    fun staysLockedWithAVaultKeyThatWasReplaced() {
        val manager = loggedIn(Fixtures.keysAnswer())
        manager.lock()

        assertThrows(GeneralSecurityException::class.java) { manager.unlockWithVaultKey(ByteArray(32) { 9 }) }

        assertEquals(SessionState.LOCKED, manager.state)
    }

    @Test
    fun logsOutEvenWhenTheServerCannotBeTold() {
        val manager = loggedIn(HttpResponse(500, "{}"))

        manager.logout()

        assertEquals(SessionState.LOGGED_OUT, manager.state)
        assertNull(manager.client)
    }

    @Test
    fun logsOutWhenTheSessionIsLost() {
        val refused = HttpResponse(401, "{}")
        val manager = loggedIn(refused, refused)

        assertThrows(Exception::class.java) { manager.client!!.send("GET", "/v1/account") }

        assertEquals(SessionState.LOGGED_OUT, manager.state)
    }
}
