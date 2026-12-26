package io.github.ownpass.android.ui.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.ownpass.android.vault.MAX_FOLDER_NAME

@Composable
fun FolderEdit(app: AppController, edit: Route.EditFolder) {
    val folders = app.folders ?: return
    var confirming by remember { mutableStateOf(false) }
    val id = edit.id
    // A folder cannot go into itself or into what is inside it.
    val without = if (id == null) emptySet() else folders.tree().filter { folder -> folders.path(folder.id).any { it.id == id } }.map { it.id }.toSet()

    fun save() {
        var saved: String? = id
        val name = edit.name
        val parent = edit.parent
        app.run({
            if (id == null) {
                saved = folders.create(name, parent)
            } else {
                folders.update(id, name, parent)
            }
        }) {
            app.typeFilter = null
            app.folderFilter = saved
            app.back()
        }
    }

    Page(
        if (id == null) "New folder" else "Edit folder",
        onBack = app::back,
        backIcon = Icons.Close,
        actions = { TextButton(::save, enabled = edit.name.isNotBlank() && !app.busy) { Text("Save") } },
    ) {
        Problem(app.message)
        Input(edit.name, { edit.name = it.take(MAX_FOLDER_NAME) }, "Name")
        FolderChoice("Inside", folders, edit.parent, without) { edit.parent = it }
        if (id != null) {
            TextButton({ confirming = true }, enabled = !app.busy) { Text("Delete folder", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (confirming && id != null) {
        val folder = folders.get(id)
        Confirm(
            "Delete this folder?",
            "What is in \"${folder?.name.orEmpty()}\" moves up one level. No items are deleted.",
            "Delete folder",
            onConfirm = {
                confirming = false
                app.run({ folders.remove(id) }) {
                    app.folderFilter = folder?.parent
                    app.back()
                }
            },
            onCancel = { confirming = false },
        )
    }
}
