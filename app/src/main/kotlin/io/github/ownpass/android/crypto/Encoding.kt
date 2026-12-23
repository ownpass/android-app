package io.github.ownpass.android.crypto

import java.util.Base64

/** Byte and text encodings used by the OwnPass formats. */
fun ByteArray.toB64u(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)

fun fromB64u(text: String): ByteArray {
    require(text.matches(Regex("[A-Za-z0-9_-]*"))) { "Not base64url" }

    return Base64.getUrlDecoder().decode(text)
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

fun fromHex(text: String): ByteArray {
    require(text.matches(Regex("([0-9a-fA-F]{2})*"))) { "Not hex" }

    return text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

fun ByteArray.toBase32(): String {
    val bits = joinToString("") { (it.toInt() and 0xff).toString(2).padStart(8, '0') }

    return bits.chunked(5).map { BASE32[it.padEnd(5, '0').toInt(2)] }.joinToString("")
}

/** Decodes RFC 4648 base32 and rejects other characters, a wrong length and non-zero trailing bits. */
fun fromBase32(text: String, byteLength: Int): ByteArray {
    val bits = text.map { character ->
        val value = BASE32.indexOf(character)
        require(value >= 0) { "Not base32" }
        value.toString(2).padStart(5, '0')
    }.joinToString("")
    require(bits.length >= byteLength * 8 && '1' !in bits.substring(byteLength * 8)) { "Not the right length" }

    return bits.substring(0, byteLength * 8).chunked(8).map { it.toInt(2).toByte() }.toByteArray()
}
