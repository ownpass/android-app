package io.github.ownpass.android.vault

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException

data class ItemField(
    val name: String,
    val label: String,
    val kind: String = "text",
    val flags: Set<String> = emptySet(),
    val choices: List<String> = emptyList(),
) {
    val secret get() = "secret" in flags
}

data class ItemType(
    val id: String,
    val label: String,
    val plural: String?,
    val subtitle: String?,
    val fields: List<ItemField>,
)

private val KINDS = setOf("text", "textarea", "url", "email", "date")
private val FLAGS = setOf(
    "secret", "password", "otp", "barcode", "barcodeFormat", "primary", "copy", "open", "optional", "expires",
)
private val TYPE_KEYS = setOf("id", "label", "plural", "subtitle", "fields")
private val FIELD_KEYS = setOf("name", "label", "type", "choices") + FLAGS
private val FIELD_NAME = Regex("[a-z][A-Za-z0-9_]{0,31}")
private val TYPE_ID = Regex("[a-z][a-z0-9-]{0,31}")

private fun JSONObject.onlyHas(allowed: Set<String>) = keys().asSequence().all { it in allowed }

private fun JSONObject.text(key: String, min: Int, max: Int): String? =
    (opt(key) as? String)?.takeIf { it.length in min..max }

private fun <T> JSONArray.values(read: (Any?) -> T) = List(length()) { read(opt(it)) }

private fun parseField(raw: Any?): ItemField? {
    if (raw !is JSONObject || !raw.onlyHas(FIELD_KEYS)) return null
    val name = (raw.opt("name") as? String)?.takeIf(FIELD_NAME::matches) ?: return null
    val label = raw.text("label", 1, 60) ?: return null
    val kind = if (raw.has("type")) raw.opt("type") as? String ?: return null else "text"
    if (kind !in KINDS) return null
    if (FLAGS.any { raw.has(it) && raw.opt(it) !is Boolean }) return null
    val choices = if (raw.has("choices")) {
        val list = raw.opt("choices") as? JSONArray ?: return null
        if (list.length() > 50) return null
        list.values { it as? String }.map { choice -> choice?.takeIf { it.length <= 60 } ?: return null }
    } else {
        emptyList()
    }

    return ItemField(name, label, kind, FLAGS.filter { raw.opt(it) == true }.toSet(), choices)
}

/**
 * A definition from the server is untrusted input (crypto-spec 7.7). It either validates in full or it is dropped:
 * unknown properties, wrong kinds, duplicate field names and a subtitle that names no field all make it invalid.
 */
fun parseItemType(raw: Any?): ItemType? {
    if (raw !is JSONObject || !raw.onlyHas(TYPE_KEYS)) return null
    val id = (raw.opt("id") as? String)?.takeIf(TYPE_ID::matches) ?: return null
    val label = raw.text("label", 1, 60) ?: return null
    val plural = if (raw.has("plural")) raw.text("plural", 0, 60) ?: return null else null
    val list = raw.opt("fields") as? JSONArray ?: return null
    if (list.length() !in 1..40) return null
    val fields = list.values(::parseField).map { it ?: return null }
    if (fields.distinctBy { it.name }.size != fields.size) return null
    val subtitle = if (raw.has("subtitle")) raw.opt("subtitle") as? String ?: return null else null
    if (subtitle != null && fields.none { it.name == subtitle }) return null

    return ItemType(id, label, plural, subtitle, fields)
}

/** The types that ship with the app, a copy of web/src/vault/builtinTypes.json. */
val builtinTypes: List<ItemType> by lazy {
    val stream = checkNotNull(ItemType::class.java.classLoader?.getResourceAsStream("builtinTypes.json"))
    val json = JSONArray(stream.bufferedReader().use { it.readText() })

    json.values { checkNotNull(parseItemType(it)) { "A built-in item type is not valid." } }
}

/**
 * The built-in types with the valid definitions of the server added and laid over them. A server definition can never
 * make a secret field of a built-in type visible: that flag stays, and a secret field it leaves out is put back.
 */
fun mergeTypes(fromServer: JSONArray): List<ItemType> {
    val original = builtinTypes.associateBy { it.id }
    val types = LinkedHashMap(original)

    for (given in fromServer.values(::parseItemType).filterNotNull()) {
        val secrets = original[given.id]?.fields.orEmpty().filter { it.secret }
        val names = secrets.map { it.name }.toSet()
        val fields = given.fields.map { if (it.name in names) it.copy(flags = it.flags + "secret") else it }
        val missing = secrets.filter { secret -> fields.none { it.name == secret.name } }
        types[given.id] = given.copy(fields = fields + missing)
    }

    return types.values.toList()
}

/** Only web addresses are ever opened from an item (crypto-spec 7.7). */
fun safeUrl(value: String): String? = try {
    val uri = URI(value.trim())

    uri.toString().takeIf { uri.scheme?.lowercase() in setOf("http", "https") && !uri.rawAuthority.isNullOrEmpty() }
} catch (e: URISyntaxException) {
    null
}
