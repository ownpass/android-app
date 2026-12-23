package io.github.ownpass.android.vault

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSyncTest {
    private val ann = user(1)
    private val server = FakeVaultServer(ann)
    private val writer = server.vault(ann)

    private fun login(name: String) = writer.create("login", name, mapOf("password" to "secret"))

    @Test
    fun readsEveryPageOfTheFeed() {
        listOf("a", "b", "c").forEach(::login)
        server.pageSize = 2
        val vault = server.vault(ann)

        val report = vault.sync()

        assertEquals(listOf("a", "b", "c"), vault.items.values.map { it.name })
        assertEquals(SyncReport(emptyList(), emptyList()), report)
    }

    @Test
    fun doesNotListASharingGroupAsAnItem() {
        writer.create("@group", "Family", mapOf("members" to "[]"))
        val vault = server.vault(ann)

        vault.sync()

        assertTrue(vault.items.isEmpty())
    }

    @Test
    fun ignoresAnOlderRevisionThanSeenBefore() {
        val item = login("a")
        val vault = server.vault(ann, MemorySeenStore(mapOf(item.id to Seen(5, false))))

        val report = vault.sync()

        assertTrue(vault.items.isEmpty())
        assertEquals(1, report.warnings.size)
    }

    @Test
    fun doesNotBringBackADeletedRecord() {
        val item = login("a")
        val vault = server.vault(ann, MemorySeenStore(mapOf(item.id to Seen(1, true))))

        val report = vault.sync()

        assertTrue(vault.items.isEmpty())
        assertEquals(1, report.warnings.size)
    }

    @Test
    fun warnsWhenAFullSyncMissesOneOfOurRecords() {
        val item = login("a")
        val vault = server.vault(ann)
        vault.sync()
        server.records.remove(item.id)
        server.cursorExpired = true

        val report = vault.sync()

        assertTrue(vault.items.isEmpty())
        assertEquals(1, report.warnings.size)
    }

    @Test
    fun reportsARecordItCannotDecrypt() {
        val item = login("a")
        server.records.getValue(item.id).put("data", "1.AAAAAAAAAAAAAAAA.AAAAAAAAAAAAAAAAAAAAAA")
        val vault = server.vault(ann)

        val report = vault.sync()

        assertEquals(listOf(item.id), report.unreadable)
    }

    @Test
    fun keepsBothVersionsOfAConflictingEdit() {
        val item = login("a")
        writer.update(item, "a", mapOf("password" to "theirs"))

        val result = writer.update(item, "a", mapOf("password" to "mine"))

        assertEquals("theirs", result.item.fields["password"])
        assertEquals("mine", result.conflictCopy?.fields?.get("password"))
        assertEquals("a (conflict)", result.conflictCopy?.name)
    }

    @Test
    fun makesNoCopyWhenBothEditsAreTheSame() {
        val item = login("a")
        writer.update(item, "a", mapOf("password" to "same"))

        val result = writer.update(item, "a", mapOf("password" to "same"))

        assertEquals(null, result.conflictCopy)
    }

    @Test
    fun keepsUnknownPayloadKeysAndRemovesEmptiedFields() {
        val item = login("a")
        item.payload.put("folder", "work").getJSONObject("fields").put("custom", "x")

        val saved = writer.update(item, "b", mapOf("password" to "")).item

        assertEquals("work", saved.payload.getString("folder"))
        assertEquals(JSONObject().put("custom", "x").toString(), saved.payload.getJSONObject("fields").toString())
    }
}
