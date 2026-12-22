package dev.sourav.qrlinko.security

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import okhttp3.Dns

/** Conservative special-use exclusions. Reject mixed answers. Only dial IPv4.
 * A fresh client receives exactly one pinned address and cannot re-resolve on retry.
 */
internal fun publicAddress(address: InetAddress): Boolean {
    val octets = address.address.map { it.toInt() and 255 }
    val (a,b,c) = octets
    if (octets.size == 16) {
        // Validate dual-stack answers even though IPv6 transport is disabled.
        return a in 32..63 && !(a == 32 && b == 1 && (c < 4 || c == 13 && octets[3] == 184)) &&
            !(a == 32 && b == 2) && !(a == 63 && b == 255 && c < 16)
    }
    return a in 1..223 && a !in setOf(10,127) &&
        !(a == 100 && b in 64..127) && !(a == 169 && b == 254) &&
        !(a == 172 && b in 16..31) &&
        !(a == 192 && (b == 168 || b == 0 || b == 88 && c == 99 ||
            b == 31 && c == 196 || b == 52 && c == 193 || b == 175 && c == 48)) &&
        !(a == 198 && (b in 18..19 || b == 51 && c == 100)) &&
        !(a == 203 && b == 0 && c == 113)
}

internal fun pin(host: String, addresses: List<InetAddress>): Dns {
    if (!addresses.all(::publicAddress)) throw UnknownHostException()
    val selected = addresses.firstOrNull { it.address.size == 4 } ?: throw UnknownHostException()
    return object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (hostname != host) throw UnknownHostException()
            return listOf(selected)
        }
    }
}

// A system lookup may ignore interrupts. Bound the number of outstanding workers and never queue.
private val resolver = ThreadPoolExecutor(0,2,15,TimeUnit.SECONDS,SynchronousQueue())

internal fun resolve(host: String): List<InetAddress> {
    val lookup = resolver.submit<List<InetAddress>> { InetAddress.getAllByName("$host.").toList() }
    return try { lookup.get(3,TimeUnit.SECONDS) } finally { lookup.cancel(true) }
}
