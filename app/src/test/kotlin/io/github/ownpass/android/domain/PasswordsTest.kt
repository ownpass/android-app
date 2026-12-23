package io.github.ownpass.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordsTest {
    @Test
    fun usesOnlyTheChosenKindsOfCharacters() {
        val length = 30

        val result = randomPassword(length, lower = false, upper = false, digits = true, symbols = false)

        assertTrue(result.text.matches(Regex("[0-9]{30}")))
    }

    @Test
    fun joinsTheAskedNumberOfWords() {
        val count = 5

        val result = wordPassphrase(count, " ", capitalize = true, number = false)

        assertEquals(5, result.text.split(' ').count { it.first().isUpperCase() })
    }

    @Test
    fun matchesTheTotpExampleOfTheRfc() {
        val secret = "otpauth://totp/x?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&digits=8"

        val result = totpCode(secret, 59_000)

        assertEquals("94287082", result?.code)
    }

    @Test
    fun saysWhenADocumentHasExpired() {
        val days = -1L

        val text = expiryText("Expires", days)

        assertEquals("Expired 1 day ago", text)
    }
}
