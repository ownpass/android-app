package io.github.ownpass.android.ui.main

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditChangedTest {
    @Test
    fun anEditStartsUnchanged() {
        val edit = Route.Edit("1", "login", "GitHub", mapOf("username" to "alex"))

        val changed = edit.changed

        assertFalse(changed)
    }

    @Test
    fun typingAValueChangesIt() {
        val edit = Route.Edit("1", "login", "GitHub", mapOf("username" to "alex"))
        edit.values["username"] = "sam"

        val changed = edit.changed

        assertTrue(changed)
    }

    @Test
    fun anEmptiedNewFieldIsNoChange() {
        val edit = Route.Edit(null, "login", "", emptyMap())
        edit.values["note"] = ""

        val changed = edit.changed

        assertFalse(changed)
    }
}
