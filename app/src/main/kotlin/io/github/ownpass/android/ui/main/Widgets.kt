package io.github.ownpass.android.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.R
import io.github.ownpass.android.ui.ControlShape
import io.github.ownpass.android.ui.Green
import io.github.ownpass.android.ui.GreenDark
import io.github.ownpass.android.ui.Line
import io.github.ownpass.android.ui.Muted
import io.github.ownpass.android.ui.Navy
import io.github.ownpass.android.ui.Porcelain
import io.github.ownpass.android.ui.SourceCodePro
import io.github.ownpass.android.ui.highlightPassword
import io.github.ownpass.android.vault.Folders

val CardShape = RoundedCornerShape(16.dp)

@Composable
fun IconAction(icon: ImageVector, label: String, tint: Color = Navy, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, label, tint = tint) }
}

/** The OwnPass mark in white on a green tile. */
@Composable
fun MarkTile(size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(Green, RoundedCornerShape(corner)).clipToBounds(), Alignment.Center) {
        // The drawable has the wide margin of a launcher icon, so it is drawn larger than the tile.
        Image(painterResource(R.drawable.ic_mark), null, Modifier.requiredSize(size * 1.4f))
    }
}

/** A top bar, a scrolling body and an optional bar at the bottom. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    backIcon: ImageVector = Icons.Back,
    leading: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {},
    bottom: @Composable () -> Unit = {},
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Porcelain).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (onBack == null) 20.dp else 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconAction(backIcon, "Back", onClick = onBack)
            leading()
            Text(title, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
            actions()
        }
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        Box(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) { bottom() }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Color.White, CardShape).border(1.dp, Line, CardShape), content = content)
}

@Composable
fun Primary(text: String, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled, shape = ControlShape) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(text)
    }
}

@Composable
fun Hint(text: String) = Text(text, color = Muted, style = MaterialTheme.typography.bodyMedium)

@Composable
fun SectionTitle(text: String) =
    Text(text, Modifier.padding(top = 8.dp), color = Muted, style = MaterialTheme.typography.titleSmall)

@Composable
fun Problem(message: String?) {
    if (message != null) Text(message, color = MaterialTheme.colorScheme.error)
}

@Composable
fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        // Material has no smaller switch. Scaling from the right edge keeps it in line with the padding.
        Switch(checked, onChange, Modifier.graphicsLayer(0.75f, 0.75f, transformOrigin = TransformOrigin(1f, 0.5f)))
    }
}

/** Picks a folder, or none. [without] leaves out folders that cannot be chosen. */
@Composable
fun FolderChoice(label: String, folders: Folders, chosen: String?, without: Set<String> = emptySet(), onChoose: (String?) -> Unit) {
    val options = listOf<Pair<String?, String>>(null to "No folder") +
        folders.tree().filter { it.id !in without }.map { folder -> folder.id to folders.path(folder.id).joinToString(" / ") { it.name } }
    Card { Choice(label, chosen, options, onChoose) }
}

/** A row that shows the chosen value and offers the others. */
@Composable
fun <T> Choice(label: String, chosen: T, options: List<Pair<T, String>>, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(label)
                Hint(options.firstOrNull { it.first == chosen }?.second ?: chosen.toString())
            }
            Icon(Icons.Down, null, tint = Muted)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { (value, text) -> DropdownMenuItem({ Text(text) }, { open = false; onChoose(value) }) }
        }
    }
}

@Composable
fun Input(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    lines: Int = 1,
    mono: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    var revealed by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = lines == 1,
        minLines = lines,
        textStyle = MaterialTheme.typography.bodyLarge.let {
            if (secret || mono) it.copy(fontFamily = SourceCodePro) else it.copy(fontFamily = it.fontFamily ?: FontFamily.Default)
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = if (secret) KeyboardType.Password else keyboard,
        ),
        visualTransformation = when {
            secret && !revealed -> PasswordVisualTransformation()
            secret || mono -> VisualTransformation { TransformedText(highlightPassword(it.text), OffsetMapping.Identity) }
            else -> VisualTransformation.None
        },
        trailingIcon = if (secret) {
            { IconAction(Icons.Eye, if (revealed) "Hide" else "Show", Muted) { revealed = !revealed } }
        } else {
            trailing
        },
    )
}

@Composable
fun Confirm(title: String, text: String, action: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onConfirm) { Text(action, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

/** A search box that is lower than a text field of Material, which is at least 56dp. It grows with large text. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    var focused by remember { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        singleLine = true,
        textStyle = style.copy(color = Navy),
        cursorBrush = SolidColor(GreenDark),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search,
        ),
        decorationBox = { field ->
            Row(
                Modifier.background(Color.White, CircleShape)
                    .border(if (focused) 2.dp else 1.dp, if (focused) GreenDark else Muted, CircleShape)
                    .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Search, null, Modifier.size(20.dp), tint = Muted)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = style, color = Muted)
                    field()
                }
            }
        },
    )
}
