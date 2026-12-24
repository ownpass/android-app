package io.github.ownpass.android.ui.main

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.vault.ItemField

/** From this width the sidebar, the list and an item fit next to each other. */
fun isTwoPane(width: Dp) = width >= 720.dp

/** The list is narrower in a window such as a tablet held upright. */
fun listWidth(window: Dp) = if (window >= 1000.dp) 380.dp else 300.dp

/** The fields a person copies to get in, and the longer ones about the item. Both keep their order. */
fun splitFields(fields: List<ItemField>): Pair<List<ItemField>, List<ItemField>> =
    fields.partition { it.kind != "url" && it.kind != "textarea" }
