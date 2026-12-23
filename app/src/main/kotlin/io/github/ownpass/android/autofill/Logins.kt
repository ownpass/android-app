package io.github.ownpass.android.autofill

import io.github.ownpass.android.domain.originOf
import io.github.ownpass.android.domain.sameSite
import io.github.ownpass.android.vault.Access
import io.github.ownpass.android.vault.Item
import io.github.ownpass.android.vault.ItemType
import io.github.ownpass.android.vault.typeOf

/** What of an item goes into a form. */
data class Login(val item: Item, val urls: List<String>, val username: String, val password: String) {
    fun isFor(url: String) = urls.any { sameSite(it, url) }
}

fun loginOf(types: List<ItemType>, item: Item): Login {
    val fields = typeOf(types, item).fields
    fun value(name: String?) = name?.let { item.fields[it] }.orEmpty()

    return Login(
        item,
        // Where to fill is what the item itself says: its website and the others added to it, one on each line.
        urls = (listOf(value(fields.firstOrNull { it.kind == "url" }?.name)) + value("otherUrls").split('\n'))
            .filter { it.isNotBlank() },
        username = value("username").ifEmpty { value(fields.firstOrNull { it.kind == "email" }?.name) },
        password = value(fields.firstOrNull { "password" in it.flags }?.name),
    )
}

/** Everything that has something to fill in, by name. */
fun logins(types: List<ItemType>, items: Collection<Item>): List<Login> = items.map { loginOf(types, it) }
    .filter { it.password.isNotEmpty() || it.username.isNotEmpty() }
    .sortedBy { it.item.name.lowercase() }

/**
 * The fields to change so that a login is also offered at [url], or null when that is not possible or not needed.
 */
fun rememberSite(login: Login, url: String): Map<String, String>? {
    val item = login.item
    if (item.type != "login" || item.access == Access.VIEW || login.isFor(url)) return null
    val address = originOf(url) ?: url
    // The website field is one a person opens, so the address of an app never goes there.
    if (item.fields["url"].isNullOrEmpty() && originOf(url) != null) return mapOf("url" to address)
    val others = item.fields["otherUrls"].orEmpty()

    return mapOf("otherUrls" to if (others.isEmpty()) address else "$others\n$address")
}

sealed interface SaveOffer {
    /** The vault has it already. */
    data object Known : SaveOffer

    data object New : SaveOffer

    data class Update(val login: Login) : SaveOffer
}

/** What saving a submitted form would do (the same rules as the browser extension). */
fun saveOffer(all: List<Login>, url: String, username: String, password: String): SaveOffer {
    val here = all.filter { it.password.isNotEmpty() && it.isFor(url) }
    val named = if (username.isEmpty()) here else here.filter { it.username.equals(username, ignoreCase = true) }
    if (named.any { it.password == password }) return SaveOffer.Known
    // Without a name it is only clear which password changed when the site has one login.
    val update = named.takeIf { username.isNotEmpty() || it.size == 1 }?.firstOrNull { it.item.access != Access.VIEW }

    return update?.let { SaveOffer.Update(it) } ?: SaveOffer.New
}
