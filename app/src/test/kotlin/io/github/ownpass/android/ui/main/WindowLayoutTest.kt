package io.github.ownpass.android.ui.main

import androidx.compose.ui.unit.dp
import io.github.ownpass.android.vault.ItemField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutTest {
    @Test
    fun aPhoneHasOnePane() {
        val width = 430.dp

        val twoPane = isTwoPane(width)

        assertFalse(twoPane)
    }

    @Test
    fun aTabletHeldUprightHasTwoPanes() {
        val width = 800.dp

        val twoPane = isTwoPane(width)

        assertTrue(twoPane)
    }

    @Test
    fun theListIsNarrowerInATabletHeldUpright() {
        val window = 800.dp

        val list = listWidth(window)

        assertEquals(300.dp, list)
    }

    @Test
    fun addressesAndNotesGoInTheSecondColumn() {
        // Arrange
        val url = ItemField("url", "Website", "url")
        val username = ItemField("username", "Username")
        val password = ItemField("password", "Password")
        val note = ItemField("note", "Note", "textarea")

        // Act
        val (main, extra) = splitFields(listOf(url, username, password, note))

        // Assert
        assertEquals(listOf(username, password), main)
        assertEquals(listOf(url, note), extra)
    }
}
