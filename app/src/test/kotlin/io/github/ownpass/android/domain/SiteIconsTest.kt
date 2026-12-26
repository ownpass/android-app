package io.github.ownpass.android.domain

import io.github.ownpass.android.FakeTransport
import io.github.ownpass.android.api.ApiClient
import io.github.ownpass.android.ok
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteIconsTest {
    private val enabled = ok("""{"icons":true}""")
    private val account = ok("""{"websiteIcons":true}""")
    private val icon = ok("""{"icon":{"type":"image/png","data":"aWNvbg=="}}""")

    @Test
    fun givesOnlyTheHostOfAnAddress() {
        val domain = iconDomain("https://Accounts.Example.com:8443/login?next=%2F")

        assertEquals("accounts.example.com", domain)
    }

    @Test
    fun ignoresAnAddressOfAnApp() {
        val domain = iconDomain("androidapp://com.example.app")

        assertNull(domain)
    }

    @Test
    fun asksOnceForTwoAddressesOfOneDomain() {
        // Arrange
        val transport = FakeTransport(enabled, account, icon)
        val icons = SiteIcons(ApiClient(transport, "https://s.test"))
        icons.load("https://example.com/a")

        // Act
        val bytes = icons.load("example.com/b")

        // Assert
        assertArrayEquals("icon".toByteArray(), bytes)
        assertEquals(3, transport.requests.size)
    }

    @Test
    fun tellsTheServerNothingWhenItDoesNoIcons() {
        val transport = FakeTransport(ok("{}"))
        val icons = SiteIcons(ApiClient(transport, "https://s.test"))

        val bytes = icons.load("https://example.com")

        assertNull(bytes)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun tellsTheServerNoDomainWhenTheAccountTurnedIconsOff() {
        // Arrange
        val transport = FakeTransport(enabled, ok("""{"websiteIcons":false}"""))
        val icons = SiteIcons(ApiClient(transport, "https://s.test"))

        // Act
        val bytes = icons.load("https://example.com")

        // Assert
        assertNull(bytes)
        assertEquals(2, transport.requests.size)
    }
}
