package io.ownpass.android

import io.ownpass.android.crypto.VaultCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The fixed values were produced by aesEncrypt() of the OwnPass Chrome extension with crypto-js.
private const val ASCII =
    "d95383cd5c47c8431f3f6ff6a37b30d40e4b0c2e80bba5eb164e9a25bde8411ek1xpA3DWASfB9x/sSGUHT1gHWu6RC+HRAoRQKULTw2DSAYR2fJ9KChL1AvWjhelccY5aRiFGobMHs/A83o8ZB9X3gMy0nDeUjM8Z8PMR9IQ="
private const val UNICODE =
    "dc8a6c069a7c948da1256048a6db7af9e8516487b1cd37484829b74efaff3b2eohR/Y07ScL6gocKqsGZkiB4UGiz6puox6vhi+jllA7Y88A2sPdzbAMjSI/nxcGEyEEvOrcXP+icre6IitNY9kg=="

class VaultCryptoTest {
    @Test
    fun decryptsDataFromTheChromeExtension() {
        val result = VaultCrypto.decrypt("master-password", ASCII)

        assertEquals("""{"identity":"alice@example.com","credential":"s3cr3t!"}""", result)
    }

    @Test
    fun decryptsNonAsciiPasswordsAndContent() {
        val result = VaultCrypto.decrypt("pässwörd ✓", UNICODE)

        assertEquals("""{"identity":"bob","credential":"héllo €"}""", result)
    }

    @Test
    fun returnsWhatWasEncrypted() {
        val encrypted = VaultCrypto.encrypt("pw", "héllo")

        val result = VaultCrypto.decrypt("pw", encrypted)

        assertEquals("héllo", result)
    }

    @Test
    fun rejectsAWrongPassword() {
        val result = VaultCrypto.decrypt("wrong", ASCII)

        assertNull(result)
    }

    @Test
    fun rejectsTamperedData() {
        val tampered = ASCII.replaceRange(80, 81, if (ASCII[80] == 'A') "B" else "A")

        val result = VaultCrypto.decrypt("master-password", tampered)

        assertNull(result)
    }
}
