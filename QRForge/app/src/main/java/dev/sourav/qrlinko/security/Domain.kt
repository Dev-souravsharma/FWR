package dev.sourav.qrlinko.security

import java.net.IDN
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class Domain(val host: String, val base: String?, val protocol: String, val familiar: Boolean) {
    val subdomains = base?.let { host.removeSuffix(it).trimEnd('.') }.orEmpty()
}

internal fun String.under(domain: String) = this == domain || endsWith(".$domain")

/** Only accept a host, never silently discard a path, port or credentials from a rule. */
fun normalizeDomain(input: String): String? {
    val name = input.trim().removeSuffix(".")
    if (name.endsWith('.')) return null
    val canonical = runCatching { IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).lowercase() }.getOrNull()
        ?: return null
    val url = "https://$canonical/".toHttpUrlOrNull() ?: return null
    return canonical.takeIf { it.length <= 253 && it == url.host && url.topPrivateDomain() != null }
}

// Small, deliberately limited visual mapping. Apply it only against the configured brands.
private fun skeleton(label: String) = IDN.toUnicode(label).lowercase().map {
    when (it) {
        'а','α' -> 'a'
        'р','ρ' -> 'p'
        'у' -> 'y'
        'е','ε' -> 'e'
        'і','1','ӏ','i' -> 'l'
        'о','ο','0' -> 'o'
        'с' -> 'c'
        'ѕ' -> 's'
        else -> it
    }
}.joinToString("")

/** Levenshtein distance <= 1 using two cursors and at most one skipped edit. */
private fun near(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    val i = a.commonPrefixWith(b).length
    return when {
        a.length > b.length -> a.substring(i + 1) == b.substring(i)
        b.length > a.length -> b.substring(i + 1) == a.substring(i)
        else -> a == b || a.substring(i + 1) == b.substring(i + 1)
    }
}

internal fun Domain.impersonates(official: Set<String>): Boolean {
    if (base == null || official.any { host.under(it) }) return false
    val label = skeleton(base.substringBefore('.'))
    val parts = subdomains.split('.').map(::skeleton)
    return official.any {
        val brand = skeleton(it.substringBefore('.'))
        brand.length >= 5 && (near(label, brand) || brand in parts || brand in label.split('-'))
    }
}
