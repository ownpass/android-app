package io.github.ownpass.android.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.ui.Amber
import io.github.ownpass.android.ui.Porcelain
import io.github.ownpass.android.ui.SourceCodePro
import io.github.ownpass.android.vault.Access
import io.github.ownpass.android.vault.Person
import io.github.ownpass.android.vault.PinState

private val PinState.text
    get() = when (this) {
        PinState.VERIFIED -> "Key verified"
        PinState.CHANGED -> "Key changed"
        PinState.PINNED, PinState.NEW -> "Key not verified"
    }

/** Four groups of four on a line, so two people can read them out. */
private fun lines(fingerprint: String) = fingerprint.split('-').chunked(4).joinToString("\n") { it.joinToString(" ") }.uppercase()

@Composable
fun ShareItem(app: AppController, id: String) {
    val vault = app.vault ?: return
    val sharing = app.sharing ?: return
    val item = vault.items[id]
    if (item == null) {
        Page("", onBack = app::back) { Hint("This item is not in your vault any more.") }
        return
    }
    var email by rememberSaveable { mutableStateOf("") }
    var access by rememberSaveable { mutableStateOf(Access.VIEW) }
    var removing by remember { mutableStateOf<Person?>(null) }
    // Bumped after a pin changes, which is not observable by itself.
    var pins by remember { mutableStateOf(0) }
    val recipients = pins.let { sharing.recipients(item) }
    val levels = listOf(Access.VIEW to "Can view", Access.EDIT to "Can edit")
    val found = pins.let {
        sharing.search(email).firstOrNull { it.entry.email.equals(email.trim(), ignoreCase = true) }
    }
    val verify = { person: Person -> vault.pins.check(person.entry.id, person.entry.publicKey); vault.pins.verify(person.entry.id); pins++ }

    Page("Share ${item.name}", onBack = app::back) {
        Problem(app.message)
        SectionTitle("Has access")
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("You", fontWeight = FontWeight.Medium)
                Hint("Owner")
            }
            recipients.forEach { (person, level) ->
                HorizontalDivider(color = Porcelain)
                Column(Modifier.padding(top = 12.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(person.entry.name, fontWeight = FontWeight.Medium)
                        Hint("${person.entry.email} · ${person.state.text}")
                        if (person.state != PinState.VERIFIED) {
                            Text(lines(person.fingerprint), fontFamily = SourceCodePro)
                            if (person.state == PinState.CHANGED) {
                                Text("Compare the new fingerprint before you accept it.", color = Amber)
                                TextButton({ vault.pins.accept(person.entry.id, person.entry.publicKey); pins++ }) {
                                    Text("Accept the new key")
                                }
                            } else {
                                TextButton({ verify(person) }) { Text("I compared it") }
                            }
                        }
                    }
                    Choice("Access", level, levels) { next -> app.run({ sharing.setAccess(item, person.entry.id, next) }) }
                    TextButton({ removing = person }, Modifier.padding(start = 4.dp), enabled = !app.busy) { Text("Remove") }
                }
            }
        }

        SectionTitle("Add someone")
        Input(email, { email = it }, "E-mail address", KeyboardType.Email)
        val already = found != null && item.shares.any { it.recipientId == found.entry.id }
        when {
            email.isBlank() -> Unit
            found == null -> Hint("No account with this address.")
            already -> Hint("This item is shared with ${found.entry.name} already.")
            else -> {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Check the key fingerprint of ${found.entry.name}", fontWeight = FontWeight.Bold)
                        Hint("Compare it in person or by phone before you share.")
                        Text(lines(found.fingerprint), fontFamily = SourceCodePro)
                        if (found.state == PinState.CHANGED) {
                            Text("This key is not the one seen before.", color = Amber)
                            TextButton({ vault.pins.accept(found.entry.id, found.entry.publicKey); pins++ }) {
                                Text("Accept the new key")
                            }
                        }
                    }
                    if (found.state != PinState.CHANGED) {
                        Toggle("I compared it", found.state == PinState.VERIFIED) { if (it) verify(found) }
                        Choice("Access", access, levels) { access = it }
                    }
                }
                Primary("Share with ${found.entry.name}", enabled = !app.busy && found.state != PinState.CHANGED, icon = Icons.Share) {
                    app.run({ sharing.share(item, found.entry.id, access) }) { email = "" }
                }
            }
        }
    }

    removing?.let { person ->
        Confirm(
            "Remove ${person.entry.name}?",
            "They will not see later changes. They may have kept a copy of what they already saw.",
            "Remove",
            onConfirm = { removing = null; app.run({ sharing.revoke(item, setOf(person.entry.id)) }) },
            onCancel = { removing = null },
        )
    }
}
