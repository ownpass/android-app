package io.github.ownpass.android.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SitesTest {
    @Test
    fun takesABareHostAsHttps() {
        val result = sameSite("Example.com", "https://example.com/login")

        assertTrue(result)
    }

    @Test
    fun doesNotMatchALookalikeHost() {
        val result = sameSite("https://example.com", "https://example.com.evil.test")

        assertFalse(result)
    }

    @Test
    fun doesNotMatchASubdomain() {
        val result = sameSite("https://example.com", "https://login.example.com")

        assertFalse(result)
    }

    @Test
    fun doesNotMatchThePlainHttpCopyOfASite() {
        val result = sameSite("https://example.com", "http://example.com")

        assertFalse(result)
    }

    @Test
    fun matchesAnAppByItsPackage() {
        val result = sameSite("androidapp://com.example", appUrl("com.example"))

        assertTrue(result)
    }

    @Test
    fun doesNotMatchAWebsiteAgainstAnApp() {
        val result = sameSite("https://com.example", appUrl("com.example"))

        assertFalse(result)
    }
}
