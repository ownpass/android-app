package io.github.ownpass.android.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SharingTest {
    private val ann = user(1)
    private val ben = user(2)
    private val cat = user(3)
    private val server = FakeVaultServer(ann, ben, cat)
    private val owner = server.vault(ann)
    private val sharing = Sharing(server.client(ann), owner, ann).apply { loadDirectory() }
    private val item = owner.create("login", "a", mapOf("password" to "secret"))

    private fun current() = owner.items.getValue(item.id)

    @Test
    fun showsASharedItemToTheRecipient() {
        sharing.share(item, ben.account.id, Access.VIEW)
        val recipient = server.vault(ben)

        recipient.sync()

        assertEquals("secret", recipient.items.getValue(item.id).fields["password"])
        assertEquals(Access.VIEW, recipient.items.getValue(item.id).access)
    }

    @Test
    fun showsAnItemThatIsSharedAgainAfterTheShareEnded() {
        sharing.share(item, ben.account.id, Access.VIEW)
        val recipient = server.vault(ben)
        recipient.sync()
        sharing.revoke(current(), setOf(ben.account.id))
        recipient.sync()
        sharing.share(current(), ben.account.id, Access.VIEW)

        val report = recipient.sync()

        assertTrue(report.warnings.isEmpty())
        assertTrue(item.id in recipient.items)
    }

    @Test
    fun givesOnlyThoseWhoStayTheNewKey() {
        sharing.share(item, ben.account.id, Access.VIEW)
        sharing.share(current(), cat.account.id, Access.EDIT)
        val removed = server.vault(ben)
        val staying = server.vault(cat)

        sharing.revoke(current(), setOf(ben.account.id))
        removed.sync()
        staying.sync()

        assertTrue(removed.items.isEmpty())
        assertEquals("secret", staying.items.getValue(item.id).fields["password"])
        assertEquals(listOf(cat.account.id), current().shares.map { it.recipientId })
    }

    @Test
    fun hidesItemsOfAnOwnerWhoseKeyChanged() {
        sharing.share(item, ben.account.id, Access.VIEW)
        val pins = Pins(MemoryPinStore()).apply { accept(ann.account.id, cat.account.publicKey) }
        val recipient = server.vault(ben, pins = pins)

        recipient.sync()

        assertTrue(recipient.items.isEmpty())
        assertEquals(ann.account.publicKey, recipient.blocked[ann.account.id]?.offered)
    }

    @Test
    fun refusesToShareWithAKeyThatDiffersFromThePin() {
        owner.pins.accept(ben.account.id, cat.account.publicKey)

        assertThrows(PinChangedException::class.java) { sharing.share(item, ben.account.id, Access.VIEW) }

        assertEquals(0, server.records.getValue(item.id).getJSONObject("shares").length())
    }
}
