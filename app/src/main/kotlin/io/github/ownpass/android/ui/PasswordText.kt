package io.github.ownpass.android.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

private val digit = SpanStyle(color = GreenDark, fontWeight = FontWeight.Medium)
private val symbol = SpanStyle(color = Amber, fontWeight = FontWeight.Medium)

/** Picks out the digits and symbols, so that a password is easier to read and type over. */
fun highlightPassword(password: String): AnnotatedString = buildAnnotatedString {
    for (char in password) {
        when {
            char.isLetter() || char.isWhitespace() || char.isSurrogate() -> append(char)
            char.isDigit() -> withStyle(digit) { append(char) }
            else -> withStyle(symbol) { append(char) }
        }
    }
}
