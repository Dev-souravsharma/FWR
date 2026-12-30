package dev.sourav.qrlinko.security

/** Split only unescaped semicolons. Never return a password to the report or history. */
internal fun wifi(value: String): Assessment {
    val invalid = Assessment(Kind.WIFI,setOf(Finding.INVALID))
    val fields = mutableMapOf<String,String>()
    val token = StringBuilder()
    var escaped = false
    for (c in value.drop(5)) {
        when {
            escaped -> {
                token.append(c)
                escaped = false
            }
            c == '\\' -> escaped = true
            c != ';' -> token.append(c)
            token.isNotEmpty() -> {
                val field = token.toString()
                val key = field.substringBefore(':')
                if (':' !in field || key in fields) return invalid
                fields[key] = field.substringAfter(':')
                token.clear()
            }
        }
    }
    if (escaped || token.isNotEmpty()) return invalid
    val ssid = fields["S"]?.takeIf { it.isNotBlank() } ?: return invalid
    val encryption = fields["T"]?.uppercase() ?: "NOPASS"
    val signals = when (encryption) {
        "NOPASS","" -> setOf(Finding.OPEN_NETWORK)
        "WPA","WPA2","WPA3","SAE" -> emptySet()
        "WEP" -> setOf(Finding.WEAK_NETWORK)
        else -> return invalid
    }
    return Assessment(Kind.WIFI, signals, Action.WIFI_SETTINGS, network = ssid to encryption.ifEmpty { "NOPASS" })
}
