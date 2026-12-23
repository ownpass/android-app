package io.github.ownpass.android.domain

import java.net.URLDecoder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class TotpOptions(val key: ByteArray, val digits: Int, val period: Int)

/** A code and how many seconds it stays valid. */
data class TotpCode(val code: String, val left: Int, val period: Int)

private fun base32(text: String): ByteArray? {
    val clean = text.replace(Regex("[\\s-]"), "").trimEnd('=').uppercase()
    if (!Regex("[A-Z2-7]{16,}").matches(clean)) return null
    var buffer = 0
    var bits = 0
    val out = mutableListOf<Byte>()
    for (c in clean) {
        buffer = ((buffer shl 5) or "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(c)) and 0xfff
        bits += 5
        if (bits >= 8) {
            bits -= 8
            out += (buffer shr bits).toByte()
        }
    }

    return out.toByteArray()
}

/** Takes a setup key, or the otpauth:// address behind a QR code. Null when it is neither (RFC 6238, SHA-1 only). */
fun parseTotp(value: String): TotpOptions? {
    var text = value.trim()
    var digits = 6
    var period = 30
    if (text.startsWith("otpauth:", ignoreCase = true)) {
        if (!text.startsWith("otpauth://totp/", ignoreCase = true)) return null
        val query = try {
            text.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
        } catch (e: IllegalArgumentException) {
            return null
        }
        if ((query["algorithm"] ?: "SHA1").uppercase() != "SHA1") return null
        digits = query["digits"]?.let { it.toIntOrNull() ?: return null } ?: 6
        period = query["period"]?.let { it.toIntOrNull() ?: return null } ?: 30
        if (digits !in 6..8 || period <= 0) return null
        text = query["secret"].orEmpty()
    }

    return base32(text)?.let { TotpOptions(it, digits, period) }
}

fun totpCode(value: String, nowMillis: Long): TotpCode? {
    val options = parseTotp(value) ?: return null
    val seconds = nowMillis / 1000
    var counter = seconds / options.period
    val message = ByteArray(8)
    for (i in 7 downTo 0) {
        message[i] = counter.toByte()
        counter = counter shr 8
    }
    val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(options.key, "HmacSHA1")) }
    val hash = mac.doFinal(message)
    val offset = hash[19].toInt() and 15
    var number = 0L
    for (i in 0 until 4) number = (number shl 8) or (hash[offset + i].toLong() and 0xff)
    var modulus = 1L
    repeat(options.digits) { modulus *= 10 }
    val code = ((number and 0x7fffffff) % modulus).toString().padStart(options.digits, '0')

    return TotpCode(code, (options.period - seconds % options.period).toInt(), options.period)
}
