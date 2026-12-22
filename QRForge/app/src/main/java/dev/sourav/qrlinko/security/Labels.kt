package dev.sourav.qrlinko.security

import dev.sourav.qrlinko.R

internal fun Risk.label() = when (this) {
    Risk.LOW -> R.string.sec_low
    Risk.SUSPICIOUS -> R.string.sec_suspicious
    Risk.HIGH -> R.string.sec_high
    Risk.UNKNOWN -> R.string.sec_unknown
}

internal fun Kind.label() = when (this) {
    Kind.WEB -> R.string.sec_web
    Kind.PAYMENT -> R.string.sec_payment
    Kind.WIFI -> R.string.sec_wifi
    Kind.OTHER -> R.string.sec_other
}

internal fun Action.label() = when (this) {
    Action.BROWSER -> R.string.sec_browser
    Action.PAYMENT -> R.string.sec_choose_payment
    Action.WIFI_SETTINGS -> R.string.sec_wifi_settings
}

internal fun Finding.label() = when (this) {
    Finding.INVALID -> R.string.sec_invalid
    Finding.UNSUPPORTED -> R.string.sec_unsupported
    Finding.CREDENTIALS -> R.string.sec_credentials
    Finding.BLOCKED -> R.string.sec_blocked
    Finding.LISTED -> R.string.sec_listed
    Finding.HTTP -> R.string.sec_http
    Finding.IP -> R.string.sec_ip
    Finding.INTERNATIONAL -> R.string.sec_international
    Finding.SHORT -> R.string.sec_short
    Finding.OPEN_NETWORK -> R.string.sec_open_network
    Finding.WEAK_NETWORK -> R.string.sec_weak_network
    Finding.LONG -> R.string.sec_long
    Finding.DEEP -> R.string.sec_deep
    Finding.ENCODED -> R.string.sec_encoded
    Finding.REDIRECT -> R.string.sec_redirect
    Finding.KEYWORDS -> R.string.sec_keywords
    Finding.IMITATION -> R.string.sec_imitation
    Finding.DOWNLOAD -> R.string.sec_download
    Finding.AMBIGUOUS -> R.string.sec_ambiguous
}

internal fun Outcome.label() = when (this) {
    Outcome.COMPLETE -> R.string.sec_complete
    Outcome.DOWNGRADE -> R.string.sec_downgrade
    Outcome.TLS_ERROR -> R.string.sec_tls_error
    Outcome.UNKNOWN -> R.string.sec_incomplete
    Outcome.REFUSED -> R.string.sec_refused
    Outcome.LOOP -> R.string.sec_loop
    Outcome.LIMIT -> R.string.sec_limit
}
