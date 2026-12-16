package dev.sourav.qrforge

import java.net.URI
import java.net.URLEncoder

val formats = linkedMapOf(
    "Website" to listOf("Website address"),
    "Text" to listOf("Message"),
    "Wi-Fi" to listOf("Network name", "WPA password (blank for open)"),
    "UPI" to listOf("UPI ID", "Payee name", "Amount in ₹ (optional)"),
    "Contact" to listOf("Full name", "Phone number"),
    "WhatsApp" to listOf("Number with country code", "Message (optional)"),
    "Email" to listOf("Email address", "Subject (optional)", "Body (optional)"),
    "Phone" to listOf("Phone number"),
    "SMS" to listOf("Phone number", "Message (optional)"),
    "Location" to listOf("Latitude", "Longitude")
)

private fun escape(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
private fun wifi(s: String) = s.map { if (it in "\\;,:\"") "\\$it" else "$it" }.joinToString("")

fun payload(type: String, first: String, second: String = "", third: String = ""): String {
    val a = first.trim()
    val b = second.trim()
    val c = third.trim()
    require(a.isNotEmpty()) { "Enter ${formats.getValue(type).first().lowercase()}." }
    fun number(value: String): String {
        val n = value.filterNot { it in " ()-" }
        require(Regex("[+]?[0-9]{5,15}").matches(n)) { "Check the phone number." }
        return n
    }
    return when (type) {
        "Website" -> {
            val url = if ("://" in a) a else "https://$a"
            val uri = runCatching { URI(url) }.getOrNull()
            require(uri?.host != null && uri.scheme.lowercase() in listOf("https", "http")) { "Enter a valid website address." }
            url
        }
        "Wi-Fi" -> if (second.isEmpty()) "WIFI:T:nopass;S:${wifi(first)};;"
            else "WIFI:T:WPA;S:${wifi(first)};P:${wifi(second)};;"
        "UPI" -> {
            require(Regex("[a-zA-Z0-9._-]+@[a-zA-Z0-9.-]+").matches(a) && b.isNotEmpty()) { "Check the UPI ID and payee name." }
            require(c.isEmpty() || (Regex("[0-9]{1,9}([.][0-9]{1,2})?").matches(c) && c.toDouble() > 0)) { "Enter a positive amount with up to two decimal places." }
            "upi://pay?pa=$a&pn=${escape(b)}&cu=INR" + if (c.isEmpty()) "" else "&am=$c"
        }
        "Contact" -> {
            val name = a.replace("\\","\\\\").replace(",","\\,").replace(";","\\;").replace(Regex("[\\r\\n]+")," ")
            "BEGIN:VCARD\r\nVERSION:3.0\r\nN:$name;;;;\r\nFN:$name\r\nTEL:${number(b)}\r\nEND:VCARD"
        }
        "Phone" -> "tel:${number(a)}"
        "WhatsApp" -> "https://wa.me/${number(a).removePrefix("+")}?text=${escape(second)}"
        "SMS" -> "sms:${number(a)}?body=${escape(second)}"
        "Email" -> {
            require(Regex("[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+[.][A-Za-z]+").matches(a)) { "Check the email address." }
            "mailto:$a?subject=${escape(b)}&body=${escape(third)}"
        }
        "Location" -> {
            require((a.toDoubleOrNull() ?: 999.0) in -90.0..90.0 && (b.toDoubleOrNull() ?: 999.0) in -180.0..180.0) { "Check latitude and longitude." }
            "geo:$a,$b"
        }
        else -> first
    }
}


fun businessCard(name:String,phone:String,email:String,company:String,role:String,site:String):String{
    fun escapeField(raw:String)=raw.trim().replace("\\","\\\\").replace(",","\\,").replace(";","\\;")
        .replace(Regex("[\\r\\n]+")," ")
    return buildString{
        append(payload("Contact",name,phone).removeSuffix("END:VCARD"))
        if(email.isNotBlank())append("EMAIL:"+payload("Email",email).removePrefix("mailto:")+"\r\n")
        if(company.isNotBlank())append("ORG:"+escapeField(company)+"\r\n")
        if(role.isNotBlank())append("TITLE:"+escapeField(role)+"\r\n")
        if(site.isNotBlank())append("URL:"+payload("Website",site)+"\r\n")
        append("END:VCARD")
    }
}
