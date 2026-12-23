package io.github.ownpass.android.api

import io.github.ownpass.android.FakeTransport
import io.github.ownpass.android.ok
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiClientTest {
    private val unauthorized = HttpResponse(401, """{"code":"unauthorized"}""")
    private val renewed = ok("""{"accessToken":"access-2","refreshToken":"refresh-2"}""")

    private fun client(transport: FakeTransport) = ApiClient(transport, "https://s.test").apply {
        setSession(Tokens("access-1", "refresh-1"))
    }

    @Test
    fun refreshesARefusedAccessTokenAndRepeatsTheRequest() {
        val transport = FakeTransport(unauthorized, renewed, ok("""{"a":1}"""))
        val client = client(transport)

        val result = client.send("GET", "/v1/account")

        assertEquals("""{"a":1}""", result)
        assertEquals("Bearer access-2", transport.requests[2].headers["Authorization"])
    }

    @Test
    fun endsTheSessionWhenTheRefreshTokenIsRefused() {
        val client = client(FakeTransport(unauthorized, unauthorized))
        var lost = 0
        client.onSessionLost = { lost++ }

        assertThrows(ApiException::class.java) { client.send("GET", "/v1/account") }

        assertEquals(1, lost)
    }

    @Test
    fun keepsTheSessionWhenTheRefreshIsRateLimited() {
        val transport = FakeTransport(unauthorized, HttpResponse(429, "{}"), ok("{}"))
        val client = client(transport)

        assertThrows(ApiException::class.java) { client.send("GET", "/v1/account") }
        client.send("GET", "/v1/account")

        assertEquals("Bearer access-1", transport.requests[2].headers["Authorization"])
    }

    @Test
    fun reportsTheProblemOfTheServer() {
        val problem = """{"code":"validation_failed","title":"Invalid","errors":[{"field":"name","message":"Too long"}]}"""
        val client = client(FakeTransport(HttpResponse(400, problem)))

        val error = assertThrows(ApiException::class.java) { client.send("POST", "/v1/devices") }

        assertEquals("validation_failed", error.code)
        assertEquals("Invalid", error.message)
        assertEquals(listOf(FieldError("name", "Too long")), error.errors)
    }

    @Test
    fun encodesTheQuery() {
        val transport = FakeTransport(ok("{}"))
        val client = client(transport)

        client.send("GET", "/v1/auth/prelogin", auth = Auth.NONE, query = mapOf("email" to "a+b@example.com"))

        assertEquals("https://s.test/v1/auth/prelogin?email=a%2Bb%40example.com", transport.requests[0].url)
    }
}
