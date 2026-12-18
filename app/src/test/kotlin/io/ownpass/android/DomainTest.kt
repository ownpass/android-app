package io.ownpass.android

import io.ownpass.android.domain.PasswordGenerator
import io.ownpass.android.domain.SiteMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    @Test
    fun matchesTheSameHostWithOrWithoutWww() {
        val result = SiteMatcher.matches("https://www.example.com/login", "https://example.com")

        assertTrue(result)
    }

    @Test
    fun doesNotMatchALookalikeHost() {
        val result = SiteMatcher.matches("https://example.com", "https://example.com.evil.test")

        assertFalse(result)
    }

    @Test
    fun doesNotMatchAnAppAgainstAWebsite() {
        val result = SiteMatcher.matches("https://com.example", SiteMatcher.appUrl("com.example"))

        assertFalse(result)
    }

    @Test
    fun generatesAPasswordWithEveryKindOfCharacter() {
        val password = PasswordGenerator.generate(20)

        assertEquals(20, password.length)
        assertTrue(password.any(Char::isLowerCase))
        assertTrue(password.any(Char::isUpperCase))
        assertTrue(password.any(Char::isDigit))
        assertTrue(password.any { !it.isLetterOrDigit() })
    }
}
