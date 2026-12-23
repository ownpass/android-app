package io.github.ownpass.android.autofill

import io.github.ownpass.android.vault.FakeVaultServer
import io.github.ownpass.android.vault.builtinTypes
import io.github.ownpass.android.vault.user
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginsTest {
    private val ann = user(1)
    private val vault = FakeVaultServer(ann).vault(ann)

    private fun login(vararg fields: Pair<String, String>) =
        loginOf(builtinTypes, vault.create("login", "Shop", mapOf(*fields)))

    @Test
    fun isForItsWebsiteAndTheOtherOnes() {
        val login = login("url" to "shop.test", "otherUrls" to "androidapp://com.shop\nhttps://pay.test")

        val result = listOf("https://shop.test", "androidapp://com.shop", "https://pay.test").map(login::isFor)

        assertEquals(listOf(true, true, true), result)
    }

    @Test
    fun remembersAnAppNextToTheWebsite() {
        val login = login("password" to "p")

        val change = rememberSite(login, "androidapp://com.shop")

        assertEquals(mapOf("otherUrls" to "androidapp://com.shop"), change)
    }

    @Test
    fun remembersAWebsiteAsTheWebsiteWhenThereIsNone() {
        val login = login("password" to "p")

        val change = rememberSite(login, "https://shop.test")

        assertEquals(mapOf("url" to "https://shop.test"), change)
    }

    @Test
    fun hasNothingToRememberForItsOwnSite() {
        val login = login("url" to "https://shop.test")

        val change = rememberSite(login, "https://shop.test")

        assertNull(change)
    }

    @Test
    fun knowsALoginThatIsSavedAlready() {
        val login = login("url" to "shop.test", "username" to "Ann", "password" to "p")

        val offer = saveOffer(listOf(login), "https://shop.test", "ann", "p")

        assertEquals(SaveOffer.Known, offer)
    }

    @Test
    fun offersToUpdateAChangedPassword() {
        val login = login("url" to "shop.test", "username" to "ann", "password" to "old")

        val offer = saveOffer(listOf(login), "https://shop.test", "ann", "new")

        assertEquals(SaveOffer.Update(login), offer)
    }

    @Test
    fun offersANewLoginForAnotherName() {
        val login = login("url" to "shop.test", "username" to "ann", "password" to "old")

        val offer = saveOffer(listOf(login), "https://shop.test", "bob", "new")

        assertEquals(SaveOffer.New, offer)
    }
}
