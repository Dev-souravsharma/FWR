package dev.sourav.qrlinko.security

import java.net.URI
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import dev.sourav.qrlinko.security.Finding.*

private val download = Regex("""\.(apk|apks|xapk|exe|msi|bat|cmd|scr|ps1|sh|js|jar|vbs|dmg|zip)(?:$|[/?&#;])""",RegexOption.IGNORE_CASE)
private val bait = Regex("""(?:login|verify|password|wallet|account|secure)[-_/=.].*(?:update|confirm|bonus|reward|verify|unlock|login)""",RegexOption.IGNORE_CASE)

internal fun web(value: String, rules: Rules): Assessment {
    val invalid = Assessment(Kind.WEB, setOf(INVALID))
    val uri = runCatching { URI(value) }.getOrNull() ?: return invalid
    val authority = uri.rawAuthority ?: return invalid
    if ('%' in authority || authority.endsWith(':') || value.any { it.isISOControl() }) return invalid
    val url = value.toHttpUrlOrNull() ?: return invalid
    val host = url.host.removeSuffix(".")
    val ip = ':' in host || host.matches(Regex("""\d+(\.\d+){3}"""))
    if (!ip && normalizeDomain(host) != host) return invalid
    if (ip && ':' !in host && host.split('.').any {
            it.length > 3 || it.toInt() > 255 || it.toInt().toString() != it
        }) return invalid
    if (!ip && host.substringAfterLast('.').matches(Regex("""(?:0x[0-9a-f]+|\d+)"""))) return invalid

    val canonical = url.newBuilder().host(host).build()
    val domain = Domain(host, canonical.topPrivateDomain(),url.scheme,host in rules.trusted)
    val decoded = url.pathSegments.joinToString("/") + "?" + url.query.orEmpty() + "#" + url.fragment.orEmpty()
    val findings = buildSet {
        if (authority.contains('@')) add(CREDENTIALS)
        if (rules.blocked.any { host.under(it) }) add(BLOCKED)
        if (rules.threats.any { host.under(it) }) add(LISTED)
        if (!url.isHttps) add(HTTP)
        if (ip) add(IP)
        if (host.split('.').any { it.startsWith("xn--") }) add(INTERNATIONAL)
        if (domain.impersonates(rules.official)) add(IMITATION)
        if (rules.shorteners.any { host.under(it) }) add(SHORT)
        if (value.length > 256) add(LONG)
        if (domain.subdomains.count { it == '.' } >= 3) add(DEEP)
        if (value.count { it == '%' } >= 8 || "%25" in value) add(ENCODED)
        if (decoded.contains("://") || url.queryParameterNames.any {
                it.lowercase() in setOf("next","url","redirect","redirect_uri","return","dest")
            }) add(REDIRECT)
        if (url.queryParameterNames.map { it.lowercase() }.distinct().size != url.querySize) add(AMBIGUOUS)
        if (bait.containsMatchIn(host + "/" + decoded)) add(KEYWORDS)
        if (download.containsMatchIn(decoded)) add(DOWNLOAD)
    }
    val allowed = findings.none { it in setOf(CREDENTIALS,BLOCKED,LISTED) }
    return Assessment(Kind.WEB, findings, Action.BROWSER.takeIf { allowed },
        canonical.toString().takeIf { allowed },domain)
}
