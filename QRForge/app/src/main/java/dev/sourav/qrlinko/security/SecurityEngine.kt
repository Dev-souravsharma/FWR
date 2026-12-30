package dev.sourav.qrlinko.security

enum class Risk { LOW, SUSPICIOUS, HIGH, UNKNOWN }
enum class Kind { WEB, PAYMENT, WIFI, OTHER }
enum class Action { BROWSER, PAYMENT, WIFI_SETTINGS }

/** Weights set warning thresholds, never a likelihood. Facts describe observable properties. */
enum class Finding(val weight: Int, val heuristic: Boolean = false) {
    INVALID(6), UNSUPPORTED(6), CREDENTIALS(6), BLOCKED(6), LISTED(6),
    HTTP(2), IP(2), INTERNATIONAL(0), SHORT(2), OPEN_NETWORK(3), WEAK_NETWORK(3),
    LONG(1,true), DEEP(2,true), ENCODED(2,true), REDIRECT(2,true),
    KEYWORDS(2,true), IMITATION(6,true), DOWNLOAD(4,true), AMBIGUOUS(2)
}

data class Rules(
    val official: Set<String> = setOf("google.com","paypal.com","apple.com","amazon.com","microsoft.com","facebook.com","netflix.com","instagram.com","amazon.in","google.co.in"),
    val shorteners: Set<String> = setOf("bit.ly","t.co","tinyurl.com","goo.gl","is.gd","rb.gy","ow.ly","buff.ly","cutt.ly","shorturl.at","rebrand.ly"),
    val blocked: Set<String> = emptySet(),
    val trusted: Set<String> = emptySet(),
    val threats: Set<String> = emptySet()
)

data class Assessment(
    val kind: Kind,
    val findings: Set<Finding> = emptySet(),
    val action: Action? = null,
    val target: String? = null,
    val domain: Domain? = null,
    val payment: Map<String,String> = emptyMap(),
    val network: Pair<String,String>? = null
) {
    val risk: Risk get() {
        val score = findings.sumOf { it.weight }
        return when {
            score >= 6 -> Risk.HIGH
            score > 0 -> Risk.SUSPICIOUS
            kind != Kind.WEB || Finding.INTERNATIONAL in findings -> Risk.UNKNOWN
            else -> Risk.LOW
        }
    }
}

class SecurityEngine(private val rules: Rules = Rules()) {
    fun analyze(raw: String): Assessment {
        if (raw.length > 8192) return Assessment(Kind.OTHER, setOf(Finding.INVALID))
        val value = raw.trim()
        return when {
            value.startsWith("upi:",true) -> payment(value)
            value.startsWith("WIFI:",true) -> wifi(value)
            value.startsWith("https:",true) || value.startsWith("http:",true) -> web(value,rules)
            Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(value) ->
                Assessment(Kind.OTHER, setOf(Finding.UNSUPPORTED))
            '.' in value && value.none { it.isWhitespace() } -> web("https://$value",rules)
            else -> Assessment(Kind.OTHER)
        }
    }
}
