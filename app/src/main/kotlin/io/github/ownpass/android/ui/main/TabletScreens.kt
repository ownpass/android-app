package io.github.ownpass.android.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.ui.ControlShape
import io.github.ownpass.android.ui.GreenDark
import io.github.ownpass.android.ui.GreenTint
import io.github.ownpass.android.ui.Line
import io.github.ownpass.android.ui.Muted
import io.github.ownpass.android.ui.Navy

/** Whether the window is wide enough for the layout with a sidebar and two panes. */
val LocalTwoPane = staticCompositionLocalOf { false }

/** The sidebar, and next to it the vault list with [content] beside it, or [content] alone outside the vault. */
@Composable
fun TabletScreen(app: AppController, width: Dp, content: @Composable () -> Unit) {
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Going elsewhere drops an edit, so ask first. During a save, stay: it returns to where it started.
    val leave: (() -> Unit) -> Unit = { go ->
        val editing = app.routes.any { it is Route.Edit }
        if (app.routes.any { it is Route.Edit && it.changed }) {
            if (!app.busy) leaving = go
        } else if (!editing || !app.busy) {
            go()
        }
    }

    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        Sidebar(app, leave)
        VerticalDivider(color = Line)
        if (app.routes.first() == Route.VaultList) {
            val selected = app.routes.asReversed().firstNotNullOfOrNull {
                when (it) {
                    is Route.Detail -> it.id
                    is Route.Edit -> it.id
                    is Route.Share -> it.id
                    else -> null
                }
            }
            Column(
                Modifier.width(listWidth(width)).fillMaxHeight().statusBarsPadding().navigationBarsPadding().imePadding()
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Vault", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleLarge)
                VaultItems(app, selected) { id -> if (id != selected) leave { app.select(id) } }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        } else {
            Centered(640.dp, Modifier.weight(1f)) { content() }
        }
    }

    leaving?.let { go ->
        Confirm(
            "Discard your changes?",
            "What you typed is not saved yet.",
            "Discard",
            onConfirm = {
                leaving = null
                go()
            },
            onCancel = { leaving = null },
        )
    }
}

/** Keeps a screen made for a phone from stretching over a wide window. */
@Composable
fun Centered(max: Dp = 480.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), Alignment.TopCenter) {
        Box(Modifier.widthIn(max = max)) { content() }
    }
}

@Composable
private fun Sidebar(app: AppController, leave: (() -> Unit) -> Unit) {
    val section = app.routes.first()

    BoxWithConstraints(Modifier.width(96.dp).fillMaxHeight().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        // Scrolls in a window that is too low for it, and keeps "Lock" at the bottom otherwise.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MarkTile(56.dp, 18.dp)
                Box(
                    Modifier.padding(top = 8.dp, bottom = 12.dp).size(56.dp).clip(RoundedCornerShape(18.dp))
                        .background(GreenDark)
                        .clickable {
                            leave {
                                app.tab(Route.VaultList)
                                app.go(Route.NewItem)
                            }
                        },
                    Alignment.Center,
                ) { Icon(Icons.Plus, "Add item", tint = Color.White) }
                listOf(
                    Triple(Route.VaultList, "Vault", Icons.Vault),
                    Triple(Route.Generator, "Generator", Icons.Dice),
                    Triple(Route.Settings, "Settings", Icons.Sliders),
                ).forEach { (route, label, icon) ->
                    SidebarItem(label, icon, section == route) { leave { app.tab(route) } }
                }
            }
            SidebarItem("Lock", Icons.Lock, false, app::lockNow)
        }
    }
}

@Composable
private fun SidebarItem(label: String, icon: ImageVector, chosen: Boolean, onClick: () -> Unit) {
    val color = if (chosen) Navy else Muted
    Column(
        Modifier.widthIn(min = 72.dp).clip(RoundedCornerShape(18.dp))
            .background(if (chosen) GreenTint else Color.White)
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = color)
        Text(
            label, color = color, style = MaterialTheme.typography.labelSmall,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/** What the right pane shows until an item is chosen. */
@Composable
fun NoSelection() {
    Box(Modifier.fillMaxSize(), Alignment.Center) { Hint("Choose an item to see it here.") }
}

/** The scrolling pane of one item, without the top bar of a phone screen. */
@Composable
fun DetailPane(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

/** The name of an item with its actions, which move to a line of their own in a narrow pane. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailHeader(name: String, tile: @Composable () -> Unit, subtitle: @Composable () -> Unit, actions: @Composable RowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.weight(1f).widthIn(min = 200.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            tile()
            Column {
                Text(name, style = MaterialTheme.typography.headlineSmall)
                subtitle()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

@Composable
fun HeaderButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.heightIn(min = 48.dp), shape = ControlShape) {
        Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(text, color = Navy)
    }
}

/** Two columns where the pane has room for them, otherwise one below the other. */
@Composable
fun Columns(first: (@Composable () -> Unit)?, second: (@Composable () -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (first != null && second != null && maxWidth >= 560.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { first() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { second() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                first?.invoke()
                second?.invoke()
            }
        }
    }
}
