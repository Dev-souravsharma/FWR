package dev.sourav.qrlinko

import org.junit.Assert.*
import org.junit.Test

class PayloadTest {
    @Test fun web() = assertEquals("https://example.com", payload("Website","example.com"))
    @Test fun text() = assertEquals(" नमस्ते ",payload("Text"," नमस्ते "))
    @Test fun phone() = assertEquals("tel:+911234567890",payload("Phone","+91 12345 67890"))
    @Test fun chat() = assertEquals("https://wa.me/911234567890?text=A%20B",payload("WhatsApp","+911234567890","A B"))
    @Test fun payment() = assertEquals("upi://pay?pa=test@bank&pn=A%20B&cu=INR&am=9.25",payload("UPI","test@bank","A B","9.25"))
    @Test fun wifiEscaping() = assertEquals("WIFI:T:WPA;S:a\\;b;P:p\\:s;;",payload("Wi-Fi","a;b","p:s"))
    @Test fun geo() = assertEquals("geo:31,76",payload("Location","31","76"))
    @Test fun contact() = assertTrue(payload("Contact","A","123456").contains("TEL:123456"))
    @Test fun mail() = assertEquals("mailto:a@b.com?subject=a%26b&body=",payload("Email","a@b.com","a&b"))
    @Test fun sms() = assertEquals("sms:123456?body=Hi",payload("SMS","123456","Hi"))
    @Test(expected = IllegalArgumentException::class) fun invalidLatitude() { payload("Location","91","1") }
    @Test(expected = IllegalArgumentException::class) fun invalidUrl() { payload("Website","ftp://example.com") }
}
