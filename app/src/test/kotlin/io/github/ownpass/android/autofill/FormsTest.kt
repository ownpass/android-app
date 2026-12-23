package io.github.ownpass.android.autofill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val CHROME = "com.android.chrome"

private fun text(id: String, value: String = "", domain: String? = null) =
    FieldInfo(id, htmlType = "text", name = "user", value = value, domain = domain)

private fun password(id: String, value: String = "", domain: String? = null, autocomplete: String = "") =
    FieldInfo(id, htmlType = "password", value = value, domain = domain, autocomplete = autocomplete)

class FormsTest {
    @Test
    fun readsASignInFormOfAWebPage() {
        val fields = listOf(text("name", "ann", "shop.test"), password("pass", "s3cret", "shop.test"))

        val form = analyzeForm(CHROME, fields)

        assertEquals(Form("https://shop.test", "name", "pass", "pass", "ann", "s3cret"), form)
    }

    @Test
    fun doesNotBelieveTheWebDomainOfAnotherApp() {
        val fields = listOf(password("pass", domain = "bank.test"))

        val form = analyzeForm("com.evil", fields)

        assertEquals("androidapp://com.evil", form?.url)
    }

    @Test
    fun offersNothingOnTheOwnScreenOfABrowser() {
        val fields = listOf(password("pass"))

        val form = analyzeForm(CHROME, fields)

        assertNull(form)
    }

    @Test
    fun leavesOutAFieldFromAFrameOfAnotherSite() {
        val fields = listOf(text("name", domain = "outer.test"), password("pass", domain = "inner.test"))

        val form = analyzeForm(CHROME, fields)

        assertNull(form?.usernameId)
    }

    @Test
    fun fillsOnlyTheCurrentPasswordOfAChangeForm() {
        val fields = listOf(
            password("old", "one", autocomplete = "current-password"),
            password("new", "two", autocomplete = "new-password"),
        )

        val form = analyzeForm("com.example", fields)

        assertEquals("old", form?.passwordId)
        assertEquals("two", form?.password)
    }

    @Test
    fun doesNotGuessWhichOfTwoPasswordsToFill() {
        val fields = listOf(password("first"), password("second"))

        val form = analyzeForm("com.example", fields)

        assertNull(form?.passwordId)
    }

    @Test
    fun findsAPageThatOnlyAsksForTheName() {
        val fields = listOf(text("name"))

        val form = analyzeForm("com.example", fields)

        assertEquals("name", form?.usernameId)
        assertNull(form?.savePasswordId)
    }

    @Test
    fun ignoresAScreenWithoutALogin() {
        val fields = listOf(FieldInfo("search", htmlType = "text", name = "q"))

        val form = analyzeForm("com.example", fields)

        assertNull(form)
    }
}
