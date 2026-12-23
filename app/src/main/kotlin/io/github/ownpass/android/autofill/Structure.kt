package io.github.ownpass.android.autofill

import android.app.assist.AssistStructure
import android.view.View
import android.view.autofill.AutofillId

/** Reads the form of what Android shows of another app's screen. */
fun readForm(structure: AssistStructure): Form<AutofillId>? {
    val fields = mutableListOf<FieldInfo<AutofillId>>()
    for (i in 0 until structure.windowNodeCount) {
        collect(structure.getWindowNodeAt(i).rootViewNode, fields)
    }

    return analyzeForm(structure.activityComponent.packageName, fields)
}

private fun collect(node: AssistStructure.ViewNode, into: MutableList<FieldInfo<AutofillId>>) {
    if (node.visibility != View.VISIBLE) return
    val id = node.autofillId
    if (node.autofillType == View.AUTOFILL_TYPE_TEXT && id != null) {
        val attributes = node.htmlInfo?.attributes?.associate { it.first.lowercase() to it.second.orEmpty() }.orEmpty()
        into += FieldInfo(
            id = id,
            hints = node.autofillHints?.toList().orEmpty(),
            htmlType = attributes["type"]?.lowercase()
                ?: "text".takeIf { node.htmlInfo?.tag.equals("input", ignoreCase = true) },
            autocomplete = attributes["autocomplete"].orEmpty().lowercase(),
            name = "${attributes["name"].orEmpty()} ${attributes["id"].orEmpty()}",
            inputType = node.inputType,
            value = node.autofillValue?.takeIf { it.isText }?.textValue?.toString().orEmpty(),
            domain = node.webDomain,
            scheme = node.webScheme,
        )
    }
    for (i in 0 until node.childCount) collect(node.getChildAt(i), into)
}
