package io.github.ownpass.android.autofill

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowsersTest {
    @Test
    fun listsABrowserThatUsesItsOwnAutofill() {
        val states = mapOf("off" to 0, "on" to 1)

        val result = notUsingAndroidAutofill(listOf("off", "on"), states::get)

        assertEquals(listOf("off"), result)
    }

    @Test
    fun leavesOutABrowserThatDoesNotSay() {
        val packages = listOf("silent")

        val result = notUsingAndroidAutofill(packages) { null }

        assertEquals(emptyList<String>(), result)
    }
}
