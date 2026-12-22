package dev.sourav.qrlinko.security

import java.net.URI
import java.net.URLDecoder

private val fields = setOf("pa","pn","am","cu","tr","tn","mc","tid","mode","orgid","purpose")
private val address = Regex("""[A-Za-z0-9][A-Za-z0-9._-]{1,127}@[A-Za-z][A-Za-z0-9.-]{1,63}""")
private val money = Regex("""[0-9]{1,10}(\.[0-9]{1,2})?""")

/** Reject ambiguous payment instructions instead of picking the first or last value.
 * Preserve the original encoding for handoff. Unknown extensions fail closed.
 */
internal fun payment(value: String): Assessment {
    val invalid = Assessment(Kind.PAYMENT,setOf(Finding.INVALID))
    val uri = runCatching { URI(value) }.getOrNull() ?: return invalid
    if (!value.startsWith("upi://pay?") || uri.rawFragment != null) return invalid
    val data = mutableMapOf<String,String>()
    for (pair in (uri.rawQuery ?: return invalid).split('&')) {
        val key = pair.substringBefore('=')
        val raw = pair.substringAfter('=',"")
        if (key !in fields || key in data || '+' in raw) return invalid
        val text = runCatching { URLDecoder.decode(raw,"UTF-8") }.getOrNull() ?: return invalid
        if (text.isBlank() || text.length > 150 || text != text.trim() ||
            text.any { it.isISOControl() || it.category == CharCategory.FORMAT || it in "&;=%#\uFFFD" }) return invalid
        data[key] = text
    }
    val amount = data["am"]
    if (!address.matches(data["pa"].orEmpty()) || "pn" !in data ||
        data["cu"] != "INR" || (amount != null && (!money.matches(amount) || amount.toBigDecimal().signum() <= 0))) return invalid
    return Assessment(Kind.PAYMENT,action = Action.PAYMENT,target = value,payment = data.toMap())
}
