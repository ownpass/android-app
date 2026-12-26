package io.github.ownpass.android.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.domain.parseTotp
import io.github.ownpass.android.domain.randomPassword
import io.github.ownpass.android.domain.strength
import io.github.ownpass.android.ui.Muted
import io.github.ownpass.android.ui.Porcelain
import io.github.ownpass.android.vault.Item
import io.github.ownpass.android.vault.ItemField
import io.github.ownpass.android.vault.searchTypes
import io.github.ownpass.android.vault.typeOf

private fun newEdit(type: String, fields: List<ItemField>): Route.Edit {
    val defaults = fields.filter { it.choices.isNotEmpty() && "optional" !in it.flags }.associate { it.name to it.choices.first() }

    return Route.Edit(null, type, "", defaults)
}

@Composable
fun NewItemList(app: AppController) {
    val vault = app.vault ?: return
    var query by rememberSaveable { mutableStateOf("") }

    Page("New item", onBack = app::back, backIcon = Icons.Close) {
        SearchField(query, { query = it }, "Search item types")
        val found = searchTypes(vault.types, query)
        if (found.isEmpty()) {
            Hint("No type matches.")
        } else {
            Card {
                found.forEachIndexed { index, type ->
                    if (index > 0) HorizontalDivider(color = Porcelain)
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                app.back()
                                app.go(newEdit(type.id, type.fields).also { it.folder = app.folderFilter })
                            }
                            .heightIn(min = 56.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.type(type.id), null)
                        Text(type.label)
                    }
                }
            }
        }
    }
}

@Composable
fun EditItem(app: AppController, edit: Route.Edit) {
    val vault = app.vault ?: return
    // The item as it was when editing started: a sync in between must show up as a conflict, not be overwritten.
    val original: Item? = edit.original ?: edit.id?.let { vault.items[it] }?.also { edit.original = it }
    if (edit.id != null && original == null) {
        Page("", onBack = app::back) { Hint("This item is not in your vault any more.") }
        return
    }
    val type = original?.let { typeOf(vault.types, it) } ?: vault.types.first { it.id == edit.type }
    val complete = edit.title.isNotBlank() &&
        type.fields.all { "optional" in it.flags || !edit.values[it.name].isNullOrEmpty() }

    fun save() {
        val values = edit.values.toMap()
        if (original == null) {
            var made: Item? = null
            var filed = true
            val folder = edit.folder
            app.run({
                val item = vault.create(edit.type, edit.title.trim(), values)
                made = item
                // The item is saved by now, so failing here must not look like it was not.
                if (folder != null) filed = runCatching { app.folders?.place(item.id, folder) }.isSuccess
            }) {
                if (!filed) app.toast("The item is saved, but it could not be put in the folder.")
                if (app.folderFilter != null) app.folderFilter = folder.takeIf { filed }
                app.back()
                made?.let { app.go(Route.Detail(it.id)) }
            }
        } else {
            var conflict: Item? = null
            app.run({ conflict = vault.update(original, edit.title.trim(), values).conflictCopy }) {
                app.back()
                conflict?.let { app.message = "Someone else changed this item. Your version is saved as \"${it.name}\"." }
            }
        }
    }

    Page(
        if (original == null) "New ${type.label.lowercase()}" else "Edit ${type.label.lowercase()}",
        onBack = app::back,
        backIcon = Icons.Close,
        actions = { TextButton(::save, enabled = complete && !app.busy) { Text("Save") } },
    ) {
        Problem(app.message)
        Input(edit.title, { edit.title = it.take(200) }, "Title")
        type.fields.forEach { field -> FieldInput(app, edit, field) }
        val folders = app.folders
        if (original == null && folders != null && folders.tree().isNotEmpty()) {
            FolderChoice("Folder", folders, edit.folder) { edit.folder = it }
        }
    }
}

@Composable
private fun FieldInput(app: AppController, edit: Route.Edit, field: ItemField) {
    val value = edit.values[field.name].orEmpty()
    val set = { next: String -> edit.values[field.name] = next }
    val label = if ("optional" in field.flags) "${field.label} (optional)" else field.label

    when {
        field.choices.isNotEmpty() -> {
            val empty = if ("optional" in field.flags) listOf("" to "Not set") else emptyList()
            // A value that another client wrote stays selectable.
            val extra = if (value.isNotEmpty() && value !in field.choices) listOf(value to value) else emptyList()
            Card { Choice(label, value, empty + field.choices.map { it to it } + extra, set) }
        }

        "password" in field.flags -> {
            Input(value, set, label, mono = true) {
                Row {
                    IconAction(Icons.Again, "Generate", Muted) { set(randomPassword(20, true, true, true, true).text) }
                    IconAction(Icons.Sliders, "Generator options", Muted) { app.go(Route.GenerateFor(edit, field.name)) }
                }
            }
            if (value.isNotEmpty()) Hint("${strength(value)} password")
        }

        "otp" in field.flags -> {
            Input(value, set, "$label setup key", secret = true)
            if (value.isNotEmpty() && parseTotp(value) == null) Hint("This is not a setup key or otpauth:// address.")
        }

        field.kind == "textarea" -> Input(value, set, label, lines = 3, mono = field.secret)
        field.secret -> Input(value, set, label, secret = true)
        field.kind == "date" -> Input(value, set, "$label, as 2027-01-31", KeyboardType.Text)
        else -> Input(
            value, set, label,
            when (field.kind) {
                "url" -> KeyboardType.Uri
                "email" -> KeyboardType.Email
                else -> KeyboardType.Text
            },
        )
    }
}
