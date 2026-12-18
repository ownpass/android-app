package io.ownpass.android

import io.ownpass.android.api.HttpResponse
import io.ownpass.android.api.OwnPassApi
import io.ownpass.android.crypto.VaultCrypto
import io.ownpass.android.data.Account
import io.ownpass.android.data.Step
import io.ownpass.android.data.Vault
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

private const val SERVER = "https://s.test"
private val ACTIVE = Account(SERVER, "alice", "device-1", true)

class VaultTest {
    private var now = 0L

    private fun vault(transport: FakeTransport, account: Account? = ACTIVE) =
        Vault(OwnPassApi(transport), MemoryAccountStore(account)) { now }

    private fun page(vararg secrets: String): HttpResponse {
        val items = secrets.mapIndexed { i, secret ->
            JSONObject().put("id", "$i").put("urlRaw", "https://a.test").put("credentials", secret)
        }

        return ok("""{"_embedded":{"user_credential":$items}}""")
    }

    @Test
    fun asksToRegisterAnUnknownDevice() {
        val transport = FakeTransport(HttpResponse(404, ""), token())
        val vault = vault(transport, account = null)

        vault.login(SERVER, "alice", "pw")

        assertEquals(Step.REGISTER_DEVICE, vault.step)
    }

    @Test
    fun countsEntriesThatCannotBeDecrypted() {
        val readable = VaultCrypto.encrypt("pw", """{"identity":"a","credential":"b"}""")
        val other = VaultCrypto.encrypt("old password", """{"identity":"c","credential":"d"}""")
        val vault = vault(FakeTransport(token(), page(readable, other)))

        vault.login(SERVER, "alice", "pw")

        assertEquals(listOf("a"), vault.credentials.map { it.identity })
        assertEquals(1, vault.unreadable)
    }

    @Test
    fun logsInAgainWhenTheTokenHasExpired() {
        val transport = FakeTransport(token("old"), page(), HttpResponse(401, ""), token("new"), page())
        val vault = vault(transport)
        vault.login(SERVER, "alice", "pw")

        vault.refresh()

        assertEquals("Bearer new", transport.requests.last().headers["Authorization"])
    }

    @Test
    fun locksAfterBeingAwayTooLong() {
        val vault = vault(FakeTransport(token(), page()))
        vault.login(SERVER, "alice", "pw")
        vault.onLeave()
        now = Vault.LOCK_AFTER_MILLIS

        vault.onReturn()

        assertEquals(Step.LOGIN, vault.step)
    }

    @Test
    fun staysUnlockedAfterAShortAbsence() {
        val vault = vault(FakeTransport(token(), page()))
        vault.login(SERVER, "alice", "pw")
        vault.onLeave()
        now = Vault.LOCK_AFTER_MILLIS - 1

        vault.onReturn()

        assertEquals(Step.UNLOCKED, vault.step)
    }
}
