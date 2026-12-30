package dev.sourav.qrlinko

import dev.sourav.qrlinko.security.*
import dev.sourav.qrlinko.security.Finding.*
import org.junit.Assert.*
import org.junit.Test

class SecurityTest {
    private val engine = SecurityEngine()
    private fun check(value: String) = engine.analyze(value)

    @Test fun suffixAndProtocol() {
        val result = check("https://shop.example.co.uk/path?q=private")
        assertEquals(Risk.LOW,result.risk)
        assertEquals("example.co.uk",result.domain?.base)
        assertEquals("shop",result.domain?.subdomains)
        assertEquals(Action.BROWSER,result.action)
        assertTrue(HTTP in check("http://example.org").findings)
        assertEquals(Risk.UNKNOWN,check("hello").risk)
    }

    @Test fun rejectAmbiguousAuthorities() {
        listOf("https:////example.org","https://","https://exa mple.org","https://example.org/%GG",
            "https://x:y@example.org","https://example.org\\@example.com","https://%65xample.com",
            "http://127.1","http://2130706433","http://0177.0.0.1").forEach {
            assertNull(it,check(it).action)
        }
    }

    @Test fun neverLaunchOpaqueSchemes() {
        listOf("javascript","file","content","intent","data","custom").forEach {
            assertNull(check("$it://example.org").action)
        }
    }

    @Test fun brandSignals() {
        listOf("paypa1.com","paypall.org","paypal.com.example.org","раypal.org",
            "xn--ypal-43d9g.org").forEach {
            assertTrue(it,IMITATION in check(it).findings)
        }
        assertFalse(IMITATION in check("accounts.google.com").findings)
        assertTrue(INTERNATIONAL in check("bücher.de").findings)
    }

    @Test fun indicators() {
        val urls = mapOf(
            IP to "http://192.0.2.1", SHORT to "https://bit.ly/a",
            DOWNLOAD to "https://example.org/foo.%61pk?x=1",
            ENCODED to "https://example.org/%252F",
            AMBIGUOUS to "https://example.org/?a=1&%61=2",
            REDIRECT to "https://example.org/?next=https%3A%2F%2Fexample.net",
            LONG to "https://example.org/" + "x".repeat(300),
            DEEP to "https://a.b.c.d.example.org",
            KEYWORDS to "https://example.org/login-reward"
        )
        urls.forEach { (signal,url) -> assertTrue(url,signal in check(url).findings) }
    }

    @Test fun trustNeverOverridesBlocks() {
        val host = normalizeDomain("EXAMPLE.org.")!!
        val rules = Rules(blocked = setOf(host),trusted = setOf(host),threats = setOf("example.net"))
        val local = SecurityEngine(rules)
        assertNull(local.analyze("https://example.org.").action)
        assertNull(local.analyze("https://a.example.org").action)
        assertFalse(local.analyze("https://a.example.org").domain!!.familiar)
        assertEquals(Risk.HIGH,local.analyze("https://example.org").risk)
        assertNotNull(local.analyze("https://notexample.org").action)
        assertNull(local.analyze("https://example.net").action)
        assertNull(normalizeDomain("co.uk"))
        assertNull(normalizeDomain("example.org/foo"))
    }

    @Test fun payments() {
        val valid = "upi://pay?pa=test@bank&pn=Example%20Name&cu=INR&am=1.20&tr=1&tn=Test"
        val result = check(valid)
        assertEquals("Example Name",result.payment["pn"])
        assertEquals(Action.PAYMENT,result.action)
        assertEquals(Risk.UNKNOWN,result.risk)
        listOf("&pa=other@bank","&%70a=other@bank","&AM=9","&am=8","#fragment","&junk").forEach {
            assertNull(check(valid + it).action)
        }
        listOf("upi://pay?pa=test@bank",valid.replace("1.20","0"),valid.replace("INR","USD"),
            valid.replace("test@bank","invalid"),valid.replace("Name","%00")).forEach {
            assertNull(check(it).action)
        }
    }

    @Test fun wifi() {
        assertTrue(OPEN_NETWORK in check("WIFI:T:nopass;S:Guest;;").findings)
        val result = check("WIFI:T:WPA;S:A\\;B;P:secret;;")
        assertEquals("A;B" to "WPA",result.network)
        assertFalse(result.toString().contains("secret"))
        assertNull(check("WIFI:S:a;S:b;;").action)
    }

    @Test fun shareContract() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.intent.action.SEND"))
        assertTrue(manifest.contains("android:mimeType=\"text/plain\""))
        val action = "android.intent.action.SEND"
        val url = "https://example.org"
        assertEquals(url,sharedLink(action,"text/plain","See $url"))
        assertNull(sharedLink(action,"text/plain","$url $url"))
        assertNull(sharedLink(action,"image/png",url))
        assertNull(sharedLink("android.intent.action.VIEW","text/plain",url))
    }
}
