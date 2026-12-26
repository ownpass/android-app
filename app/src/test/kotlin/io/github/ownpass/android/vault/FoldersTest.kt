package io.github.ownpass.android.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class FoldersTest {
    private val ann = user(1)
    private val server = FakeVaultServer(ann)

    private fun folders() = Folders(server.client(ann), ann).apply { load() }

    private fun Folders.paths() = tree().map { folder -> path(folder.id).joinToString("/") { it.name } }

    @Test
    fun readsBackWhatAnotherDeviceWrote() {
        val writer = folders()
        val work = writer.create("Work", null)
        writer.create("Servers", work)

        val reader = folders()

        assertEquals(listOf("Work", "Work/Servers"), reader.paths())
    }

    @Test
    fun sendsNoFolderNameToTheServer() {
        folders().create("Work", null)

        val stored = server.folders.getValue(ann.account.id).first

        assertFalse(stored.contains("Work"))
    }

    @Test
    fun makesTheChangeAgainWhenAnotherDeviceWroteFirst() {
        val first = folders()
        val second = folders()
        first.create("Home", null)

        second.create("Work", null)

        assertEquals(listOf("Home", "Work"), second.paths())
    }

    @Test
    fun movesWhatIsInADeletedFolderUp() {
        // Arrange
        val folders = folders()
        val work = folders.create("Work", null)
        val servers = folders.create("Servers", work)
        folders.place("record", servers)

        // Act
        folders.remove(servers)

        // Assert
        assertEquals(work, folders.folderOf("record"))
    }

    @Test
    fun takesARecordOutOfItsFolder() {
        val folders = folders()
        folders.place("record", folders.create("Work", null))

        folders.place("record", null)

        assertNull(folders.folderOf("record"))
    }

    @Test
    fun refusesToMoveAFolderIntoItself() {
        val folders = folders()
        val work = folders.create("Work", null)
        val servers = folders.create("Servers", work)

        assertThrows(IllegalArgumentException::class.java) { folders.update(work, "Work", servers) }
    }
}
