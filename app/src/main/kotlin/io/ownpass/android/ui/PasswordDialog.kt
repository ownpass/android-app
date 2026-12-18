package io.ownpass.android.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText

fun askPassword(activity: Activity, onPassword: (String) -> Unit) {
    val input = EditText(activity).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }
    val dialog = AlertDialog.Builder(activity)
        .setTitle("Confirm your password")
        .setView(input)
        .setPositiveButton("OK") { _, _ -> onPassword(input.text.toString()) }
        .setNegativeButton("Cancel", null)
        .create()
    dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    dialog.show()
}
