package io.github.ownpass.android.ui.main

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.domain.SiteIcons
import io.github.ownpass.android.domain.totpCode
import io.github.ownpass.android.ui.Amber
import io.github.ownpass.android.ui.GreenDark
import io.github.ownpass.android.ui.GreenTint
import io.github.ownpass.android.ui.Muted
import io.github.ownpass.android.ui.Porcelain
import io.github.ownpass.android.vault.Folder
import io.github.ownpass.android.vault.Item
import io.github.ownpass.android.vault.ItemType
import io.github.ownpass.android.vault.fingerprintOf
import io.github.ownpass.android.vault.primaryField
import io.github.ownpass.android.vault.summarize
import io.github.ownpass.android.vault.typeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Composable
fun TabBar(app: AppController) {
    // A large window has the sidebar instead.
    if (LocalTwoPane.current) return

    NavigationBar(
        modifier = Modifier.height(60.dp),
        containerColor = Color.White,
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) {
        listOf(
            Triple(Route.VaultList, "Vault", Icons.Vault),
            Triple(Route.Generator, "Generator", Icons.Dice),
            Triple(Route.Settings, "Settings", Icons.Sliders),
        ).forEach { (route, label, icon) ->
            NavigationBarItem(
                selected = app.routes.last() == route,
                onClick = { app.tab(route) },
                icon = { Icon(icon, null, Modifier.size(20.dp)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
}

/** What the person has to know about the last sync. */
@Composable
private fun Warnings(app: AppController) {
    val vault = app.vault ?: return
    val report = app.report
    vault.blocked.forEach { (owner, key) ->
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("The key of ${app.sharing?.nameOf(owner) ?: "an account"} changed", fontWeight = FontWeight.Bold)
                Hint("Their items are hidden. Compare the new fingerprint with them before you accept it.")
                Hint("Before: ${fingerprintOf(key.pinned)}")
                Hint("Now: ${fingerprintOf(key.offered)}")
                TextButton({ app.acceptKey(owner) }) { Text("Accept the new key") }
            }
        }
    }
    if (app.foldersFailed) Text("Your folders could not be loaded.", color = Amber)
    report?.warnings?.forEach { Text(it, color = Amber) }
    report?.unreadable?.size?.takeIf { it > 0 }?.let { Text("$it items cannot be decrypted.", color = Amber) }
}

@Composable
fun VaultList(app: AppController) {
    if (app.vault == null) return

    Box(Modifier.fillMaxSize()) {
        Page(
            "Vault",
            leading = { MarkTile(36.dp, 10.dp, Modifier.padding(end = 2.dp)) },
            actions = { IconAction(Icons.Lock, "Lock vault", onClick = app::lockNow) },
            bottom = { TabBar(app) },
            scroll = false,
        ) {
            VaultItems(app, selected = null, open = { app.go(Route.Detail(it)) })
        }
        FloatingActionButton(
            { app.go(Route.NewItem) },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 96.dp),
            containerColor = GreenDark, contentColor = Color.White,
        ) { Icon(Icons.Plus, "Add item") }
    }
}

/** The search box, the filter and the items. [selected] is the item that is shown next to the list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColumnScope.VaultItems(app: AppController, selected: String?, open: (String) -> Unit) {
    val vault = app.vault ?: return
    val twoPane = LocalTwoPane.current
    var filtering by remember { mutableStateOf(false) }
    val types = vault.types
    val items = vault.items.values.map { it to typeOf(types, it) }.sortedBy { it.first.name.lowercase() }
    val counts = items.groupingBy { it.second.id }.eachCount()
    val filter = app.typeFilter?.takeIf { it in counts }
    val folders = app.folders
    val tree = folders?.tree().orEmpty()
    // A folder that was deleted, here or on another device, shows everything again.
    val folder = tree.firstOrNull { it.id == app.folderFilter }
    val inFolder = { id: String -> items.count { folders?.folderOf(it.first.id) == id } }
    val words = app.query.lowercase().split(' ').filter { it.isNotEmpty() }
    // A search looks through the whole vault, also from inside a folder.
    val opened = folder?.takeIf { words.isEmpty() }
    val subfolders = opened?.let { folders?.children(it.id) }.orEmpty()
    val shown = items.filter { (item, type) ->
        val sub = type.subtitle?.let { name -> item.fields[name].takeIf { type.fields.none { it.name == name && it.secret } } }
        val text = "${item.name} ${sub.orEmpty()} ${type.label}".lowercase()
        val here = if (folder != null) opened == null || folders?.folderOf(item.id) == folder.id else filter == null || type.id == filter
        here && words.all(text::contains)
    }
    val label = { id: String -> items.first { it.second.id == id }.second.let { it.plural ?: it.label } }
    val choose = { type: String?, folderId: String? ->
        app.typeFilter = type
        app.folderFilter = folderId
        filtering = false
    }
    val newFolder = {
        filtering = false
        app.go(Route.EditFolder(null, "", folder?.id))
    }
    val options = {
        buildList {
            add(FilterOption("All items", Icons.Vault, items.size, filter == null && folder == null) { choose(null, null) })
            tree.forEach {
                add(FilterOption(it.name, Icons.Folder, inFolder(it.id), it.id == folder?.id, it.depth) { choose(null, it.id) })
            }
            if (folders?.available == true) add(FilterOption("New folder", Icons.Plus, null, false, onClick = newFolder))
            counts.keys.sortedBy { label(it).lowercase() }.forEach {
                add(FilterOption(label(it), Icons.type(it), counts.getValue(it), folder == null && it == filter) { choose(it, null) })
            }
        }
    }

    // Back goes up one folder before it leaves the list.
    BackHandler(folder != null && app.routes.size == 1) { app.folderFilter = folder?.parent }

    SearchField(app.query, { app.query = it }, "Search your vault")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).clickable { filtering = true }
                    .heightIn(min = 44.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    folder?.name ?: filter?.let(label) ?: "All items", Modifier.weight(1f, fill = false),
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("${folder?.let { inFolder(it.id) } ?: filter?.let { counts[it] } ?: items.size}", color = Muted)
                Icon(Icons.Down, null, Modifier.size(18.dp))
            }
            // A large window has room for a menu under the button; a phone gets a sheet.
            if (twoPane) {
                DropdownMenu(filtering, { filtering = false }, Modifier.width(300.dp)) {
                    options().forEach { FilterRow(it) }
                }
            }
        }
        if (folder != null) {
            TextButton(newFolder) { Text("New folder") }
            TextButton({ app.go(Route.EditFolder(folder.id, folder.name, folder.parent)) }) { Text("Edit") }
        }
    }
    // The pane next to the list shows the message of any other screen.
    if (!twoPane || app.routes.last() == Route.VaultList) Problem(app.message)
    Warnings(app)
    if (app.busy) Hint("Please wait")
    if (!app.busy && shown.isEmpty() && subfolders.isEmpty()) {
        Hint(
            when {
                items.isEmpty() -> "Your vault is empty. Tap + to add your first item."
                opened != null -> "No items in this folder."
                else -> "Nothing found."
            },
        )
    }
    val rows = subfolders.size + shown.size
    val shape = { index: Int ->
        val top = if (index == 0) 16.dp else 0.dp
        val end = if (index == rows - 1) 16.dp else 0.dp

        RoundedCornerShape(top, top, end, end)
    }
    LazyColumn(Modifier.weight(1f)) {
        itemsIndexed(subfolders, key = { _, it -> "folder:${it.id}" }) { index, sub ->
            Column(Modifier.clip(shape(index)).background(Color.White)) {
                FolderRow(sub, inFolder(sub.id)) { app.folderFilter = sub.id }
                if (index < rows - 1) HorizontalDivider(color = Porcelain)
            }
        }
        itemsIndexed(shown, key = { _, it -> it.first.id }) { index, (item, type) ->
            val chosen = item.id == selected
            val row = subfolders.size + index
            Column(Modifier.clip(shape(row)).background(if (chosen) GreenTint else Color.White)) {
                ItemRow(app, item, type, chosen) { open(item.id) }
                if (row < rows - 1) HorizontalDivider(color = Porcelain)
            }
        }
    }

    if (filtering && !twoPane) {
        ModalBottomSheet({ filtering = false }, containerColor = Color.White) {
            Text("Show", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.padding(10.dp)) {
                itemsIndexed(options()) { _, option -> FilterRow(option) }
            }
        }
    }
}

private class FilterOption(
    val text: String,
    val icon: ImageVector,
    val count: Int?,
    val chosen: Boolean,
    val depth: Int = 0,
    val onClick: () -> Unit,
)

@Composable
private fun FolderRow(folder: Folder, count: Int, open: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 62.dp).padding(start = 12.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).background(Porcelain, RoundedCornerShape(12.dp)), Alignment.Center) {
            Icon(Icons.Folder, null, Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(folder.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (count == 1) "1 item" else "$count items", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Chevron, null, tint = Muted)
    }
}

@Composable
private fun FilterRow(option: FilterOption) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (option.chosen) GreenTint else Color.White)
            .clickable(onClick = option.onClick)
            .heightIn(min = 52.dp).padding(start = (14 + minOf(option.depth, 5) * 16).dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(option.icon, null, Modifier.size(22.dp))
        Text(option.text, Modifier.weight(1f))
        option.count?.let { Text("$it", color = Muted) }
        if (option.chosen) Icon(Icons.Check, "Chosen", Modifier.size(20.dp), tint = GreenDark)
    }
}

/** The icon of the website of an item, and the icon of its type until that is there or without one. */
@Composable
fun TypeTile(type: String, icons: SiteIcons? = null, url: String = "", background: Color = Porcelain) {
    val cached = remember(icons, url) { icons?.cached(url)?.let(::decodeIcon) }
    val image by produceState(cached, icons, url) {
        // The row may be reused for another item.
        value = cached
        if (value == null && icons != null && url.isNotEmpty()) {
            value = withContext(Dispatchers.IO) { downloads.withPermit { icons.load(url)?.let(::decodeIcon) } }
        }
    }

    Box(Modifier.size(40.dp).background(background, RoundedCornerShape(12.dp)), Alignment.Center) {
        val shown = image
        if (shown == null) {
            Icon(Icons.type(type), null, Modifier.size(21.dp))
        } else {
            Image(shown, null, Modifier.size(24.dp))
        }
    }
}

private val downloads = Semaphore(4)

/** Null when the bytes are no image, or one that is far too large to be an icon. */
private fun decodeIcon(bytes: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..1024 || bounds.outHeight !in 1..1024) return null

    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

@Composable
private fun ItemRow(app: AppController, item: Item, type: ItemType, selected: Boolean, open: () -> Unit) {
    val summary = summarize(item, type, { app.sharing?.nameOf(it) })
    val primary = primaryField(item, type)

    Row(Modifier.padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(onClick = open).heightIn(min = 62.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TypeTile(type.id, app.icons, item.fields["url"].orEmpty(), if (selected) Color.White else Porcelain)
            Column {
                Text(item.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    summary.text, color = if (summary.warning) Amber else Muted,
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (primary == null || "barcode" in primary.flags) {
            IconAction(Icons.Chevron, "Open ${item.name}", Muted, open)
        } else {
            val what = if ("otp" in primary.flags) "one-time code" else primary.label.lowercase()
            IconAction(Icons.Copy, "Copy ${item.name} $what", Muted) {
                val value = item.fields.getValue(primary.name)
                val copied = if ("otp" in primary.flags) totpCode(value, System.currentTimeMillis())?.code else value
                if (copied == null) {
                    app.toast("This is not a valid setup key.")
                } else {
                    app.copy(what.replaceFirstChar { it.uppercase() }, copied, primary.secret)
                }
            }
        }
    }
}
