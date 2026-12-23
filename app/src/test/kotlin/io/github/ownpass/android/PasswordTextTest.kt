package io.github.ownpass.android

import io.github.ownpass.android.ui.Amber
import io.github.ownpass.android.ui.GreenDark
import io.github.ownpass.android.ui.highlightPassword
import org.junit.Assert.assertEquals
import org.junit.Test

class PasswordTextTest {
    @Test
    fun keepsThePasswordUnchanged() {
        val password = "a1# b\uD83D\uDD11"

        val highlighted = highlightPassword(password)

        assertEquals(password, highlighted.text)
    }

    @Test
    fun colorsDigitsAndSymbolsButNotLetters() {
        val password = "a1#"

        val highlighted = highlightPassword(password)

        val colored = highlighted.spanStyles.map { it.start to it.item.color }
        assertEquals(listOf(1 to GreenDark, 2 to Amber), colored)
    }
}
