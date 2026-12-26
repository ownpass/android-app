package io.github.ownpass.android.ui.main

import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import io.github.ownpass.android.domain.daysUntil
import io.github.ownpass.android.domain.expiryText
import io.github.ownpass.android.domain.totpCode
import io.github.ownpass.android.ui.Amber
import io.github.ownpass.android.ui.Muted
import io.github.ownpass.android.ui.Porcelain
import io.github.ownpass.android.ui.SourceCodePro
import io.github.ownpass.android.ui.highlightPassword
import io.github.ownpass.android.vault.Access
import io.github.ownpass.android.vault.Item
import io.github.ownpass.android.vault.ItemField
import io.github.ownpass.android.vault.primaryField
import io.github.ownpass.android.vault.safeUrl
import io.github.ownpass.android.vault.typeOf
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy")

private fun day(time: String) = try {
    DAY.format(Instant.parse(time).atZone(ZoneId.systemDefault()))
} catch (e: java.time.format.DateTimeParseException) {
    time
}

@Composable
fun ItemDetail(app: AppController, id: String) {
    val vault = app.vault ?: return
    val item = vault.items[id]
    if (item == null) {
        Page("", onBack = app::back) { Hint(if (app.busy) "Please wait" else "This item is not in your vault any more.") }
        return
    }
    val type = typeOf(vault.types, item)
    var menu by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val owner = item.access == Access.OWNER
    val primary = primaryField(item, type)

    val moreMenu: @Composable () -> Unit = {
        Box {
            IconAction(Icons.More, "More options") { menu = true }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    { Text(if (owner) "Delete" else "Remove from my vault") },
                    { menu = false; confirming = true },
                )
            }
        }
    }
    val edit = { app.go(Route.Edit(id, item.type, item.name, item.fields)) }
    val share = { app.go(Route.Share(id)) }

    val barcode = type.fields.firstOrNull { "barcode" in it.flags && !item.fields[it.name].isNullOrEmpty() }
    val barcodeCard: @Composable () -> Unit = {
        if (barcode != null) {
            val format = type.fields.firstOrNull { "barcodeFormat" in it.flags }?.let { item.fields[it.name] }
            Barcode(item.fields.getValue(barcode.name), format.orEmpty())
        }
    }
    val filled = type.fields.filter { !item.fields[it.name].isNullOrEmpty() && "barcodeFormat" !in it.flags }
    val copyPrimary: @Composable () -> Unit = {
        if (primary != null && "otp" !in primary.flags) {
            Primary("Copy ${primary.label.lowercase()}", icon = Icons.Copy) {
                app.copy(primary.label, item.fields.getValue(primary.name), primary.secret)
            }
        }
    }
    val folders = app.folders
    val folderCard: @Composable () -> Unit = {
        if (folders != null && folders.tree().isNotEmpty()) {
            FolderChoice("Folder", folders, folders.folderOf(id)) { chosen ->
                app.run({ folders.place(id, chosen) }) {
                    // The list follows the item, so it does not drop out of view.
                    if (app.folderFilter != null) app.folderFilter = chosen
                    app.toast("Item moved")
                }
            }
        }
    }
    val subtitle: @Composable () -> Unit = {
        Hint("${type.label} · changed ${day(item.updatedAt)}")
        if (!owner) Hint("Shared by ${app.sharing?.nameOf(item.ownerId) ?: "someone"}")
    }

    if (LocalTwoPane.current) {
        DetailPane {
            DetailHeader(
                name = item.name,
                tile = { TypeTile(type.id, app.icons, item.fields["url"].orEmpty(), Color.White) },
                subtitle = subtitle,
            ) {
                if (owner) HeaderButton("Share", Icons.Share, share)
                if (item.access != Access.VIEW) HeaderButton("Edit", Icons.Edit, edit)
                moreMenu()
            }
            Problem(app.message)
            val (main, extra) = splitFields(filled)
            Columns(
                first = if (barcode == null && main.isEmpty()) null else {
                    {
                        barcodeCard()
                        FieldCard(app, item, main)
                        // A card number is what a person at a till is after.
                        if (barcode != null) copyPrimary()
                    }
                },
                second = if (extra.isEmpty()) null else {
                    { FieldCard(app, item, extra) }
                },
            )
            folderCard()
        }
    } else {
        Page(
            "",
            onBack = app::back,
            actions = {
                if (owner) IconAction(Icons.Share, "Share", onClick = share)
                if (item.access != Access.VIEW) IconAction(Icons.Edit, "Edit", onClick = edit)
                moreMenu()
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeTile(type.id, app.icons, item.fields["url"].orEmpty())
                Column(Modifier.padding(start = 12.dp)) {
                    Text(item.name, style = MaterialTheme.typography.headlineSmall)
                    subtitle()
                }
            }
            Problem(app.message)
            barcodeCard()
            FieldCard(app, item, filled)
            copyPrimary()
            folderCard()
        }
    }

    if (confirming) {
        Confirm(
            if (owner) "Delete ${item.name}?" else "Remove ${item.name}?",
            if (owner) "This cannot be undone. People you shared it with lose it too." else "The owner keeps it.",
            if (owner) "Delete" else "Remove",
            onConfirm = {
                confirming = false
                app.run({
                    if (owner) vault.delete(item) else vault.leave(item)
                    // Tidying only: a place left behind for an item that is gone does no harm.
                    if (folders?.folderOf(id) != null) runCatching { folders.place(id, null) }
                }) { app.back() }
            },
            onCancel = { confirming = false },
        )
    }
}

@Composable
private fun FieldCard(app: AppController, item: Item, fields: List<ItemField>) {
    if (fields.isEmpty()) return

    Card {
        fields.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = Porcelain)
            FieldRow(app, item, field)
        }
    }
}

@Composable
private fun FieldRow(app: AppController, item: Item, field: ItemField) {
    val context = LocalContext.current
    val value = item.fields.getValue(field.name)
    var revealed by remember(item.id, field.name) { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val otp = "otp" in field.flags
    if (otp) {
        LaunchedEffect(value) {
            while (true) {
                delay(1000)
                now = System.currentTimeMillis()
            }
        }
    }
    val code = if (otp) totpCode(value, now) else null

    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(field.label, color = Muted, style = MaterialTheme.typography.bodySmall)
            when {
                otp && code == null -> Text("This is not a valid setup key.", color = Amber)
                code != null -> {
                    Text(code.code.chunked((code.code.length + 1) / 2).joinToString(" "), fontFamily = SourceCodePro, fontSize = 22.sp)
                    Hint("${code.left} seconds left")
                }
                field.secret && !revealed -> Text("••••••••••••")
                field.secret -> Text(highlightPassword(value), fontFamily = SourceCodePro)
                else -> Text(AnnotatedString(value))
            }
            if ("expires" in field.flags) {
                daysUntil(value)?.takeIf { it <= 30 }?.let { Text(expiryText(field.label, it), color = Amber) }
            }
        }
        if (field.secret && !otp) {
            IconAction(Icons.Eye, "${if (revealed) "Hide" else "Show"} ${field.label.lowercase()}", Muted) { revealed = !revealed }
        }
        val url = if (field.kind == "url" || "open" in field.flags) safeUrl(if ("://" in value) value else "https://$value") else null
        if (url != null) {
            IconAction(Icons.Open, "Open ${field.label.lowercase()}", Muted) {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: android.content.ActivityNotFoundException) {
                    app.toast("No app can open this address.")
                }
            }
        }
        if (!otp || code != null) {
            IconAction(Icons.Copy, "Copy ${field.label.lowercase()}", Muted) {
                app.copy(field.label, code?.code ?: value, field.secret)
            }
        }
    }
}

/** The number as a shop scanner reads it: EAN-13 when it is one, else Code 128, or a QR code when asked for. */
private fun encodeBarcode(number: String, format: String): BitMatrix? {
    val text = number.filterNot { it.isWhitespace() || it == '-' }
    if (!Regex("[ -~]{1,40}").matches(text)) return null
    val digits = if (Regex("\\d{12}").matches(text)) "0$text" else text
    val wanted = when {
        format == "QR code" -> BarcodeFormat.QR_CODE
        format == "EAN-13 or UPC-A" -> BarcodeFormat.EAN_13
        format != "Code 128" && Regex("\\d{13}").matches(digits) -> BarcodeFormat.EAN_13
        else -> BarcodeFormat.CODE_128
    }
    fun write(type: BarcodeFormat, content: String) =
        MultiFormatWriter().encode(content, type, 0, 0, mapOf(EncodeHintType.MARGIN to 4))

    return try {
        write(wanted, if (wanted == BarcodeFormat.EAN_13) digits else text)
    } catch (e: IllegalArgumentException) {
        // A wrong check digit: with no format asked for, the number is still drawn.
        if (format == "EAN-13 or UPC-A") null else write(BarcodeFormat.CODE_128, text)
    }
}

@Composable
private fun Barcode(number: String, format: String) {
    val matrix = remember(number, format) { encodeBarcode(number, format) }
    if (matrix == null) {
        Text("This number cannot be drawn as a barcode.", color = Amber)
        return
    }
    BrightScreen()
    val square = matrix.height > 1
    Card {
        Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp), Alignment.Center) {
            Canvas(if (square) Modifier.fillMaxWidth(0.7f).aspectRatio(1f) else Modifier.fillMaxWidth().height(120.dp)) {
                val width = size.width / matrix.width
                val height = size.height / matrix.height
                for (x in 0 until matrix.width) {
                    for (y in 0 until matrix.height) {
                        if (matrix.get(x, y)) drawRect(Color.Black, Offset(x * width, y * height), Size(width + 0.5f, height + 0.5f))
                    }
                }
            }
        }
        Text(number, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp), fontFamily = SourceCodePro)
    }
    Hint("Screen brightness is raised while this is open.")
}

@Composable
private fun BrightScreen() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(Unit) {
        val window = activity.window
        fun brightness(value: Float) {
            window.attributes = window.attributes.apply { screenBrightness = value }
        }
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL)
        onDispose { brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
}
