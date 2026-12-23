package io.github.ownpass.android.vault

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemTypesTest {
    @Test
    fun loadsTheBuiltInTypes() {
        val types = builtinTypes

        assertTrue(types.any { it.id == "login" })
    }

    @Test
    fun doesNotLetTheServerRevealASecretField() {
        val secret = builtinTypes.first { it.id == "login" }.fields.first { it.secret }.name
        val given = """[{"id":"login","label":"Login","fields":[{"name":"$secret","label":"Shown","secret":false}]}]"""

        val merged = mergeTypes(JSONArray(given))

        assertTrue(merged.first { it.id == "login" }.fields.first { it.name == secret }.secret)
    }

    @Test
    fun dropsInvalidDefinitions() {
        val field = """{"name":"a","label":"A"}"""
        val given = """[
            {"id":"one","label":"One","fields":[$field],"extra":1},
            {"id":"two","label":"Two","fields":[$field,$field]},
            {"id":"three","label":"Three","subtitle":"b","fields":[$field]},
            {"id":"four","label":"Four","fields":[{"name":"a","label":"A","secret":"yes"}]},
            {"id":"five","label":5,"fields":[$field]}
        ]"""

        val merged = mergeTypes(JSONArray(given))

        assertEquals(builtinTypes, merged)
    }

    @Test
    fun opensOnlyWebAddresses() {
        val address = "javascript:alert(1)"

        val url = safeUrl(address)

        assertNull(url)
    }
}
