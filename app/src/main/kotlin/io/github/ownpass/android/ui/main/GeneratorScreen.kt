package io.github.ownpass.android.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ownpass.android.domain.randomPassword
import io.github.ownpass.android.domain.rate
import io.github.ownpass.android.domain.sentencePassphrase
import io.github.ownpass.android.domain.wordPassphrase
import io.github.ownpass.android.ui.GreenDark
import io.github.ownpass.android.ui.Line
import io.github.ownpass.android.ui.Muted
import io.github.ownpass.android.ui.Navy
import io.github.ownpass.android.ui.SourceCodePro
import io.github.ownpass.android.ui.highlightPassword
import kotlin.math.roundToInt

private enum class Mode { Characters, Words, Sentence }

private val SEPARATORS = listOf("-" to "Hyphen -", " " to "Space", "." to "Dot .", "_" to "Underscore _")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Count(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row {
            Text(label, Modifier.weight(1f))
            Text("$value", fontWeight = FontWeight.Bold)
        }
        val state = rememberSliderState(value.toFloat(), 0, range.first.toFloat()..range.last.toFloat())
        Slider(
            state, { state.value = it; onChange(it.roundToInt()) },
            // A round handle on a thin line, to match the switches.
            thumb = { Box(Modifier.size(20.dp).background(GreenDark, CircleShape)) },
            track = {
                SliderDefaults.Track(
                    it, Modifier.height(4.dp), drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp,
                )
            },
        )
    }
}

/** One bar in equal parts, because exactly one mode is in use. */
@Composable
private fun ModePicker(chosen: Mode, onChoose: (Mode) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Line, CardShape).padding(4.dp).selectableGroup()) {
        Mode.entries.forEach { mode ->
            val selected = mode == chosen
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (selected) Color.White else Color.Transparent)
                    .selectable(selected, role = Role.Tab) { onChoose(mode) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    mode.name, color = if (selected) Navy else Muted,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** [onUse] is set when the generator was opened to fill a field. */
@Composable
fun GeneratorPage(app: AppController, onUse: ((String) -> Unit)? = null) {
    var mode by rememberSaveable { mutableStateOf(Mode.Characters) }
    var length by rememberSaveable { mutableStateOf(20) }
    var lower by rememberSaveable { mutableStateOf(true) }
    var upper by rememberSaveable { mutableStateOf(true) }
    var digits by rememberSaveable { mutableStateOf(true) }
    var symbols by rememberSaveable { mutableStateOf(true) }
    var words by rememberSaveable { mutableStateOf(5) }
    var separator by rememberSaveable { mutableStateOf("-") }
    var capitals by rememberSaveable { mutableStateOf(true) }
    var number by rememberSaveable { mutableStateOf(true) }
    var sentences by rememberSaveable { mutableStateOf(2) }
    var again by remember { mutableStateOf(0) }

    // Not saveable: a generated password must not end up in saved instance state.
    val made = remember(mode, length, lower, upper, digits, symbols, words, separator, capitals, number, sentences, again) {
        when (mode) {
            Mode.Characters -> randomPassword(length, lower, upper, digits, symbols)
            Mode.Words -> wordPassphrase(words, separator, capitals, number)
            Mode.Sentence -> sentencePassphrase(sentences)
        }
    }

    Page(
        "Generator",
        onBack = if (onUse == null) null else app::back,
        actions = { IconAction(Icons.Again, "Generate again") { again++ } },
        bottom = { if (onUse == null) TabBar(app) },
    ) {
        ModePicker(mode) { mode = it }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    highlightPassword(made.text.ifEmpty { "Choose at least one kind of character." }),
                    fontFamily = SourceCodePro, fontSize = 20.sp,
                )
                if (made.text.isNotEmpty()) Hint("${rate(made.bits)} · about ${made.bits.roundToInt()} bits")
            }
        }
        Card {
            when (mode) {
                Mode.Characters -> {
                    Count("Length", length, 8..64) { length = it }
                    Toggle("Lowercase", lower) { lower = it }
                    Toggle("Uppercase", upper) { upper = it }
                    Toggle("Digits", digits) { digits = it }
                    Toggle("Symbols", symbols) { symbols = it }
                }

                Mode.Words -> {
                    Count("Number of words", words, 3..10) { words = it }
                    Choice("Separator", separator, SEPARATORS) { separator = it }
                    Toggle("Capital letters", capitals) { capitals = it }
                    Toggle("Include a number", number) { number = it }
                }

                Mode.Sentence -> Count("Number of sentences", sentences, 1..4) { sentences = it }
            }
        }
        if (onUse != null) Primary("Use this password", enabled = made.text.isNotEmpty()) { onUse(made.text) }
        Primary("Copy", enabled = made.text.isNotEmpty(), icon = Icons.Copy) { app.copy("Password", made.text, true) }
    }
}
