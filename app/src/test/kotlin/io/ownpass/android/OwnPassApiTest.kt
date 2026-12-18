package io.ownpass.android

import io.ownpass.android.api.ApiException
import io.ownpass.android.api.HttpResponse
import io.ownpass.android.api.OwnPassApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OwnPassApiTest {
    @Test
    fun readsTheApiAddressFromTheControlPanel() {
        val api = OwnPassApi(FakeTransport(ok("""{"server_url":"https://api.example.com/"}""")))

        val server = api.resolveServer("panel.example.com")

        assertEquals("https://api.example.com", server)
    }

    @Test
    fun usesTheEnteredAddressWithoutAControlPanelConfig() {
        val api = OwnPassApi(FakeTransport(HttpResponse(404, "<html>")))

        val server = api.resolveServer("https://api.example.com/")

        assertEquals("https://api.example.com", server)
    }

    @Test
    fun refusesPlainHttp() {
        assertThrows(IllegalArgumentException::class.java) { OwnPassApi.normalizeUrl("http://example.com") }
    }

    @Test
    fun followsPagesOnTheConfiguredServerOnly() {
        val first = """{"_embedded":{"user_credential":[{"id":"1","urlRaw":"https://a.test","title":null,"credentials":"x"}]},
            "_links":{"next":{"href":"http://elsewhere.test/?page=2"}}}"""
        val second = """{"_embedded":{"user_credential":[{"id":"2","urlRaw":"https://b.test","credentials":"y"}]},"_links":{}}"""
        val transport = FakeTransport(ok(first), ok(second))

        val result = OwnPassApi(transport).credentials("https://s.test", "t", "d")

        assertEquals(listOf("1", "2"), result.map { it.id })
        assertEquals("https://s.test/user/credential?page=2", transport.requests[1].url)
    }

    @Test
    fun reportsTheServersErrorText() {
        val api = OwnPassApi(FakeTransport(HttpResponse(401, """{"error_description":"Invalid password"}""")))

        val error = assertThrows(ApiException::class.java) { api.login("https://s.test", "a", "b") }

        assertEquals("Invalid password", error.message)
    }
}
