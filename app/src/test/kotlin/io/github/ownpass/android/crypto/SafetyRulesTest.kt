package io.github.ownpass.android.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyRulesTest {
    private val key = ByteArray(32) { 7 }
    private val kdf = Kdf(1, "argon2id", 65536, 3, 1, "00".repeat(16))

    @Test
    fun refusesKdfSettingsOutsideTheRanges() {
        val bad = listOf(
            kdf.copy(version = 2), kdf.copy(algorithm = "argon2i"), kdf.copy(memoryKiB = 1024),
            kdf.copy(memoryKiB = 999999), kdf.copy(iterations = 1), kdf.copy(parallelism = 4), kdf.copy(salt = "zz"),
        )

        bad.forEach { assertThrows(IllegalArgumentException::class.java) { it.requireAllowed() } }
    }

    @Test
    fun refusesAWrongContextAndAnUnknownSuite() {
        val sealed = encrypt(key, "secret".toByteArray(), "a")

        assertThrows(Exception::class.java) { decrypt(key, sealed, "b") }
        assertThrows(IllegalArgumentException::class.java) { decrypt(key, "2" + sealed.drop(1), "a") }
    }

    @Test
    fun refusesALowOrderPublicKey() {
        val zero = ByteArray(32)

        assertThrows(Exception::class.java) { x25519(key, zero) }
    }

    @Test
    fun makesUuidv7IdsThatSortByTime() {
        val earlier = uuidv7(1_700_000_000_000)

        val later = uuidv7(1_700_000_001_000)

        assertTrue(earlier.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")))
        assertTrue(earlier < later)
    }

    @Test
    fun refusesBase32WithTheWrongLengthOrLeftoverBits() {
        val twoBytes = byteArrayOf(1, 2).toBase32()

        val decoded = fromBase32(twoBytes, 2)

        assertEquals("0102", decoded.toHex())
        assertThrows(IllegalArgumentException::class.java) { fromBase32(twoBytes, 3) }
        assertThrows(IllegalArgumentException::class.java) { fromBase32("AB", 1) }
    }
}
