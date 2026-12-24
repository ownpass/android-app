package io.github.ownpass.android.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.autofill.Login
import io.github.ownpass.android.autofill.SaveOffer
import io.github.ownpass.android.autofill.logins
import io.github.ownpass.android.autofill.rememberSite
import io.github.ownpass.android.autofill.saveOffer
import io.github.ownpass.android.domain.randomPassword
import io.github.ownpass.android.ui.ControlShape
import io.github.ownpass.android.ui.GreenDark
import io.github.ownpass.android.ui.Porcelain
import io.github.ownpass.android.vault.typeOf

/** How a website or app is named to the person. */
private fun siteName(url: String) = url.substringAfter("://")

/** A sheet at the bottom, over the app that is being filled in. */
@Composable
private fun Sheet(title: String, subtitle: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color(0x73001422)).clickable(onClick = onClose))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().statusBarsPadding()
                .background(Porcelain, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                // Takes the taps, so that they do not reach the dimmed area behind.
                .clickable(interactionSource = null, indication = null) {}
                .imePadding().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Hint(subtitle)
                }
                IconAction(Icons.Close, "Dismiss", onClick = onClose)
            }
            content()
        }
    }
}

@Composable
fun FillSheet(app: AppController, url: String, onFill: (String, String) -> Unit, onClose: () -> Unit) {
    val vault = app.vault ?: return
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Login?>(null) }

    if (adding) {
        BackHandler { adding = false }
        SaveLogin(app, url, "", "", onSaved = onFill, onClose = { adding = false })
        return
    }

    val all = logins(vault.types, vault.items.values)
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }
    val shown = if (searching) {
        all.filter { login -> words.all { "${login.item.name} ${login.username}".lowercase().contains(it) } }
    } else {
        all.filter { it.isFor(url) }
    }

    Sheet("Fill with OwnPass", siteName(url), onClose) {
        if (searching) SearchField(query, { query = it }, "Search your vault")
        Problem(app.message)
        if (shown.isEmpty()) {
            Hint(
                when {
                    app.busy -> "Please wait"
                    searching -> "Nothing found."
                    else -> "You have no login for this address yet."
                },
            )
        } else {
            Card(Modifier.weight(1f, fill = false)) {
                LazyColumn {
                    itemsIndexed(shown, key = { _, it -> it.item.id }) { index, login ->
                        if (index > 0) HorizontalDivider(color = Porcelain)
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    if (login.isFor(url)) onFill(login.username, login.password) else asking = login
                                }
                                .heightIn(min = 62.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TypeTile(typeOf(vault.types, login.item).id, app.icons, login.item.fields["url"].orEmpty())
                            Column(Modifier.weight(1f)) {
                                Text(login.item.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Hint(login.username.ifEmpty { "No username" })
                            }
                            Text("Fill", color = GreenDark, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (!searching) {
            OutlinedButton({ searching = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = ControlShape) {
                Text("Search the whole vault")
            }
        }
        TextButton({ adding = true }, Modifier.fillMaxWidth()) { Text("Save a new login") }
    }

    asking?.let { login -> OtherSite(app, login, url, onFill) { asking = null } }
}

/** A login that was not saved for this address is only filled in after the person has seen where it goes. */
@Composable
private fun OtherSite(app: AppController, login: Login, url: String, onFill: (String, String) -> Unit, onCancel: () -> Unit) {
    val vault = app.vault ?: return
    val change = rememberSite(login, url)

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Fill in here?") },
        text = {
            Text("\"${login.item.name}\" is not saved for ${siteName(url)}. Only fill it in if you trust this address.")
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (change != null) {
                    TextButton(
                        {
                            val item = login.item
                            app.run({ vault.update(item, item.name, item.fields + change) }) {
                                onFill(login.username, login.password)
                            }
                        },
                        enabled = !app.busy,
                    ) { Text("Fill and remember") }
                }
                TextButton({ onFill(login.username, login.password) }) { Text("Fill once") }
                TextButton(onCancel) { Text("Cancel") }
            }
        },
    )
}

/**
 * Saves a login that was typed in another app, or one made here. [onSaved] gets what to fill in the form, if the form
 * is still there.
 */
@Composable
fun SaveLogin(
    app: AppController,
    url: String,
    typedName: String,
    typedPassword: String,
    onSaved: ((String, String) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val vault = app.vault ?: return
    var title by rememberSaveable { mutableStateOf(siteName(url)) }
    var username by rememberSaveable { mutableStateOf(typedName) }
    // Deliberately not saveable: the password must not end up in saved instance state.
    var password by remember { mutableStateOf(typedPassword) }

    val offer = saveOffer(logins(vault.types, vault.items.values), url, username.trim(), password)
    val update = (offer as? SaveOffer.Update)?.login
    val done = { onSaved?.invoke(username.trim(), password) ?: onClose() }

    fun create() {
        val isApp = url.startsWith("androidapp:")
        val fields = mapOf("username" to username.trim(), "password" to password, (if (isApp) "otherUrls" else "url") to url)
        app.run({ vault.create("login", title.trim(), fields) }) { done() }
    }

    fun change(login: Login) {
        val field = typeOf(vault.types, login.item).fields.firstOrNull { "password" in it.flags }?.name ?: return
        app.run({ vault.update(login.item, login.item.name, login.item.fields + (field to password)) }) { done() }
    }

    Sheet("Save login", siteName(url), onClose) {
        if (update == null) Input(title, { title = it.take(200) }, "Title")
        Input(username, { username = it }, "Username")
        Input(password, { password = it }, "Password", secret = true)
        if (onSaved != null) {
            TextButton({ password = randomPassword(20, true, true, true, true).text }) { Text("Generate a password") }
        }
        Problem(app.message)
        when {
            // The vault is read right after unlocking: saving before that would make a double.
            app.syncedAt == null -> Hint(if (app.busy) "Please wait" else "Your vault has not been read yet.")
            password.isNotEmpty() && offer == SaveOffer.Known -> Hint("This login is already in your vault.")
            else -> {
                if (update != null) {
                    Primary("Update \"${update.item.name}\"", enabled = !app.busy && password.isNotEmpty()) { change(update) }
                }
                Primary(
                    if (update == null) "Save to OwnPass" else "Save as a new login",
                    enabled = !app.busy && title.isNotBlank() && password.isNotEmpty(),
                ) { create() }
            }
        }
    }
}
