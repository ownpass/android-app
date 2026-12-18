package io.ownpass.android.domain

import java.security.SecureRandom

object PasswordGenerator {
    private val GROUPS = listOf(
        "abcdefghijklmnopqrstuvwxyz",
        "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
        "0123456789",
        "!@#$%^&*()-_=+[]{};:,.?",
    )

    /** At least one character of every group. */
    fun generate(length: Int = 20, random: SecureRandom = SecureRandom()): String {
        require(length >= GROUPS.size) { "A password needs at least ${GROUPS.size} characters." }
        val all = GROUPS.joinToString("")
        val chars = GROUPS.map { it[random.nextInt(it.length)] }.toMutableList()
        repeat(length - chars.size) { chars += all[random.nextInt(all.length)] }
        chars.shuffle(random)

        return chars.joinToString("")
    }
}
