package dev.sourav.qrlinko

import dev.sourav.qrlinko.security.*
import java.net.InetAddress
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.*
import org.junit.Test

class InspectionTest {
    private val engine = SecurityEngine()
    private val public = InetAddress.getByAddress(byteArrayOf(8,8,8,8))
    private val start = "https://example.org/"
    private fun mock(response: (String) -> Headers) =
        Inspector(engine,{ listOf(public) }) { url,_ -> response(url.toString()) }

    @Test fun chainReanalyzesDownload() {
        val report = mock {
            if (it == start) Headers(302,1,"https://example.com/update.apk")
            else Headers(200,2,attachment = true)
        }.inspect(start)
        assertEquals(Outcome.COMPLETE,report.outcome)
        assertTrue(Finding.DOWNLOAD in report.hops.last().report.findings)
        assertEquals("example.com",report.hops.last().report.domain?.host)
    }

    @Test fun stopAtBoundaries() {
        assertEquals(Outcome.LOOP,mock { Headers(301,1,"/#x") }.inspect(start).outcome)
        assertEquals(Outcome.DOWNGRADE,mock { Headers(302,1,"http://example.com") }.inspect(start).outcome)
        var count = 0
        assertEquals(Outcome.LIMIT,mock { Headers(307,1,"/" + ++count) }.inspect(start).outcome)
        assertEquals(5,count)
        for (url in listOf("https://localhost","https://192.168.1.1","https://[::1]","https://x:y@example.org",
            "https://example.org:444","file:///abc")) {
            assertEquals(Outcome.REFUSED,mock { error("unexpected request") }.inspect(url).outcome)
        }
    }

    @Test fun blockAndCredentialChecksApplyToEveryHop() {
        val local = SecurityEngine(Rules(blocked = setOf("example.net")))
        for (target in listOf("https://a.example.net","https://u:p@example.org/","https://[::1]/")) {
            var requests = 0
            val inspector = Inspector(local,{ listOf(public) }) { _,_ ->
                requests++
                Headers(302,1,target)
            }
            assertEquals(Outcome.REFUSED,inspector.inspect(start).outcome)
            assertEquals(1,requests)
        }
    }

    @Test fun cancellationPreventsFirstLookup() {
        var lookedUp = false
        val inspector = Inspector(engine,{ lookedUp = true; listOf(public) }) { _,_ -> Headers(200,1) }
        assertEquals(Outcome.UNKNOWN,inspector.inspect(start) { false }.outcome)
        assertFalse(lookedUp)
    }

    @Test fun errorsAreUnknown() {
        assertEquals(Outcome.UNKNOWN,mock { throw SocketTimeoutException() }.inspect(start).outcome)
        assertEquals(Outcome.UNKNOWN,mock { Headers(405,1) }.inspect(start).outcome)
        assertEquals(Outcome.TLS_ERROR,mock { throw SSLHandshakeException("test") }.inspect(start).outcome)
    }

    @Test fun refuseSpecialAddresses() {
        for (literal in listOf("0.0.0.0","10.1.2.3","100.64.0.1","127.0.0.1","169.254.169.254",
            "172.16.1.1","192.168.0.1","192.0.2.1","198.18.0.1","203.0.113.1","224.0.0.1",
            "240.0.0.1","::1","fe80::1","ff02::1","fc00::1","2001:db8::1","64:ff9b::1")) {
            assertFalse(literal,publicAddress(InetAddress.getByName(literal)))
        }
    }

    @Test fun pinnedUntilNextHopAndMixedRebindingRefused() {
        var lookups = 0
        var calls = 0
        val result = Inspector(engine,{
            if (++lookups == 1) listOf(public) else listOf(public,InetAddress.getLoopbackAddress())
        }) { url,dns ->
            calls++
            repeat(2) { assertEquals(listOf(public),dns.lookup(url.host)) }
            Headers(302,1,"/next")
        }.inspect(start)
        assertEquals(1,calls)
        assertEquals(2,lookups)
        assertEquals(Outcome.UNKNOWN,result.outcome)
    }
}
