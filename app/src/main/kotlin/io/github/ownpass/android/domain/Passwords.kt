package io.github.ownpass.android.domain

import java.security.SecureRandom
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlin.math.log2

/** A generated password. [bits] counts the choices the generator really made. */
data class Generated(val text: String, val bits: Double)

enum class Strength { Weak, Fair, Strong }

fun rate(bits: Double) = if (bits < 60) Strength.Weak else if (bits < 90) Strength.Fair else Strength.Strong

private fun estimateBits(password: String): Double {
    var pool = 0
    if (password.any { it in 'a'..'z' }) pool += 26
    if (password.any { it in 'A'..'Z' }) pool += 26
    if (password.any { it in '0'..'9' }) pool += 10
    if (password.any { it !in 'a'..'z' && it !in 'A'..'Z' && it !in '0'..'9' }) pool += 10

    return password.length * log2(maxOf(pool, 1).toDouble())
}

/** A rough estimate, good enough to flag short or one-word passwords. */
fun strength(password: String) = rate(estimateBits(password))

private val random = SecureRandom()

private fun <T> List<T>.pick() = this[random.nextInt(size)]

private fun words(name: String): List<String> {
    val stream = checkNotNull(Generated::class.java.classLoader?.getResourceAsStream("words-$name.txt"))

    return stream.bufferedReader().use { reader -> reader.readLines().filter { it.isNotEmpty() } }
}

private val eff by lazy { words("eff") }
private val adjectives by lazy { words("adjectives") }
private val nouns by lazy { words("nouns") }
private val verbs by lazy { words("verbs") }
private val adverbs by lazy { words("adverbs") }

fun randomPassword(length: Int, lower: Boolean, upper: Boolean, digits: Boolean, symbols: Boolean): Generated {
    val chars = (if (lower) "abcdefghijklmnopqrstuvwxyz" else "") +
        (if (upper) "ABCDEFGHIJKLMNOPQRSTUVWXYZ" else "") +
        (if (digits) "0123456789" else "") +
        (if (symbols) "!@#$%^&*()" else "")
    if (chars.isEmpty()) return Generated("", 0.0)
    val text = String(CharArray(length) { chars[random.nextInt(chars.length)] })

    return Generated(text, length * log2(chars.length.toDouble()))
}

/** Random words from the EFF list, optionally with one digit behind one of them. */
fun wordPassphrase(count: Int, separator: String, capitalize: Boolean, number: Boolean): Generated {
    val picked = MutableList(count) { eff.pick() }
    if (capitalize) picked.replaceAll { word -> word.replaceFirstChar { it.uppercase() } }
    var bits = count * log2(eff.size.toDouble())
    if (number) {
        val at = random.nextInt(count)
        picked[at] = picked[at] + random.nextInt(10)
        bits += log2(10.0 * count)
    }

    return Generated(picked.joinToString(separator), bits)
}

/** Nonsense that reads as a sentence, such as "14 brave otters paint 3 wooden lanterns calmly." */
fun sentencePassphrase(sentences: Int): Generated {
    fun count() = (2 + random.nextInt(98)).toString()
    val text = List(sentences) {
        listOf(
            count(), adjectives.pick(), nouns.pick(), verbs.pick(),
            count(), adjectives.pick(), nouns.pick(), adverbs.pick(),
        ).joinToString(" ") + "."
    }.joinToString(" ")
    val clause = 2 * (log2(98.0) + log2(adjectives.size.toDouble()) + log2(nouns.size.toDouble())) +
        log2(verbs.size.toDouble()) + log2(adverbs.size.toDouble())

    return Generated(text, sentences * clause)
}

/** Days until a date such as 2027-01-31, negative when it has passed. Null when it is not a date. */
fun daysUntil(value: String, today: LocalDate = LocalDate.now()): Long? = try {
    ChronoUnit.DAYS.between(today, LocalDate.parse(value))
} catch (e: DateTimeParseException) {
    null
}

fun expiryText(label: String, days: Long): String {
    val renews = label.contains("renew", ignoreCase = true)
    fun count(n: Long) = if (n == 1L) "1 day" else "$n days"

    return when {
        days < 0 -> if (renews) "Renewal was due ${count(-days)} ago" else "Expired ${count(-days)} ago"
        days == 0L -> if (renews) "Renews today" else "Expires today"
        else -> "${if (renews) "Renews in" else "Expires in"} ${count(days)}"
    }
}
