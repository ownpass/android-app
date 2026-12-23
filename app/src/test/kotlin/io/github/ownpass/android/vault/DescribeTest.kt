package io.github.ownpass.android.vault

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DescribeTest {
    private fun item(type: String, vararg fields: Pair<String, String>) = Item(
        "1", "me", 1, Access.OWNER, type, "Name", fields.toMap(), emptyList(), "", "", ByteArray(32), JSONObject(),
    )

    private fun summary(item: Item) =
        summarize(item, typeOf(builtinTypes, item), { null }, LocalDate.parse("2026-12-19"))

    @Test
    fun warnsAboutAWeakPassword() {
        val item = item("login", "username" to "ann", "password" to "abc")

        val result = summary(item)

        assertEquals(Summary("Weak password", true), result)
    }

    @Test
    fun warnsAboutADocumentThatExpiresSoon() {
        val item = item("identity", "expires" to "2027-01-08")

        val result = summary(item)

        assertEquals(Summary("Expires in 20 days", true), result)
    }

    @Test
    fun treatsTheFieldsOfAnUnknownTypeAsSecret() {
        val item = item("mystery", "code" to "123")

        val type = typeOf(builtinTypes, item)

        assertEquals(listOf(true), type.fields.map { it.secret })
    }

    @Test
    fun findsATypeByAnotherName() {
        val query = "router"

        val found = searchTypes(builtinTypes, query)

        assertEquals("wifi", found.first().id)
    }
}
