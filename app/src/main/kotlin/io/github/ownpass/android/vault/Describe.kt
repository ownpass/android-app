package io.github.ownpass.android.vault

import io.github.ownpass.android.domain.Strength
import io.github.ownpass.android.domain.daysUntil
import io.github.ownpass.android.domain.expiryText
import io.github.ownpass.android.domain.strength
import java.time.LocalDate

/** Other words people use for the built-in types, a copy of web/src/vault/typeHints.ts. */
private val ALIASES = mapOf(
    "login" to "website,site,account,password,sign in,username,web",
    "mfa" to "authenticator,mfa,multi-factor,totp,one-time code,otp,2fa,two-factor,two-step,2-step verification",
    "note" to "text,memo,document,secure note",
    "card" to "credit card,debit card,bank card,visa,mastercard,payment",
    "loyalty" to "shop,store,points,membership,barcode,rewards,customer card",
    "licence" to "license,software,product key,serial",
    "wifi" to "wi-fi,wireless,network,router,internet",
    "identity" to "passport,id,id card,driving licence,driver license,document",
    "bank" to "iban,account number,savings,checking",
    "contact" to "person,address book,phone,address",
    "recovery" to "backup codes,recovery key,reset code",
    "ssh" to "key,private key,server,terminal,git",
    "api" to "token,access key,developer,secret key",
    "database" to "db,sql,mysql,postgres,mongo",
    "email" to "mail,smtp,imap,inbox",
    "subscription" to "renewal,membership,plan,streaming",
    "crypto" to "wallet,seed phrase,bitcoin,ethereum,recovery phrase",
).mapValues { it.value.split(',') }

private val POPULAR = listOf("login", "note", "card", "wifi", "loyalty", "mfa")

/** A type the app does not know: nothing about its fields is assumed to be safe to show. */
fun typeOf(types: List<ItemType>, item: Item): ItemType {
    val known = types.firstOrNull { it.id == item.type }
    val listed = known?.fields.orEmpty()
    val others = item.fields.keys.filter { name -> listed.none { it.name == name } }
        .map { ItemField(it, it, flags = setOf("secret", "optional")) }

    return ItemType(item.type, known?.label ?: item.type, known?.plural, known?.subtitle, listed + others)
}

/** Every word has to match the name, an alias or a field label. The popular types come first. */
fun searchTypes(types: List<ItemType>, query: String): List<ItemType> {
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }

    return types.filter { type ->
        val texts = listOf(type.label, type.plural.orEmpty()) + ALIASES[type.id].orEmpty() + type.fields.map { it.label }
        words.all { word -> texts.any { it.lowercase().contains(word) } }
    }.sortedWith(
        compareBy<ItemType> { POPULAR.indexOf(it.id).let { at -> if (at < 0) POPULAR.size else at } }.thenBy { it.label },
    )
}

/** The line under the name of an item: what is wrong with it comes first. */
data class Summary(val text: String, val warning: Boolean)

fun summarize(item: Item, type: ItemType, nameOf: (String) -> String?, today: LocalDate = LocalDate.now()): Summary {
    val warnings = mutableListOf<String>()
    if (type.fields.any { "password" in it.flags && item.fields[it.name]?.let(::strength) == Strength.Weak }) {
        warnings += "Weak password"
    }
    type.fields.filter { "expires" in it.flags }
        .mapNotNull { field -> item.fields[field.name]?.let { daysUntil(it, today) }?.let { field to it } }
        .minByOrNull { it.second }
        ?.takeIf { it.second <= 30 }
        ?.let { (field, days) -> warnings += expiryText(field.label, days) }

    val shown = type.fields.firstOrNull { it.name == type.subtitle && !it.secret }?.let { item.fields[it.name] }
        ?: type.label
    val sharing = when {
        item.access != Access.OWNER -> "Shared by ${nameOf(item.ownerId) ?: "someone"}"
        item.shares.isNotEmpty() -> "shared with " +
            (item.shares.singleOrNull()?.let { nameOf(it.recipientId) } ?: "${item.shares.size} people")
        else -> null
    }
    val parts = warnings.ifEmpty { mutableListOf(shown) }.toMutableList()
    if (sharing != null) {
        if (item.access != Access.OWNER) parts.add(0, sharing) else parts += sharing
    }

    return Summary(parts.joinToString(" · ").replaceFirstChar { it.uppercase() }, warnings.isNotEmpty())
}

/** The field the copy button of a row takes: the primary one, else the one-time code. */
fun primaryField(item: Item, type: ItemType): ItemField? {
    val filled = type.fields.filter { !item.fields[it.name].isNullOrEmpty() }

    return filled.firstOrNull { "primary" in it.flags } ?: filled.firstOrNull { "otp" in it.flags }
        ?: filled.firstOrNull { "copy" in it.flags }
}
