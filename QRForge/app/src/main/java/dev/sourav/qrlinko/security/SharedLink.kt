package dev.sourav.qrlinko.security

/** Extract only a single unambiguous link. Never access stream URIs or the clipboard. */
fun sharedLink(action: String?, type: String?, text: CharSequence?): String? {
    if (action != "android.intent.action.SEND" || type != "text/plain" || text == null || text.length > 8192) return null
    val input = text.toString().trim()
    val links = Regex("""(?i)(?:^|\s)((?:https?://|upi://)\S+)""").findAll(input).toList()
    return links.singleOrNull()?.groupValues?.get(1) ?: input.takeIf { links.isEmpty() && it.isNotBlank() }
}
