package dev.sourav.qrlinko.security

import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class Outcome { COMPLETE, UNKNOWN, TLS_ERROR, REFUSED, DOWNGRADE, LOOP, LIMIT }
internal data class Headers(
    val status: Int,
    val expires: Long,
    val location: String? = null,
    val attachment: Boolean = false
)
internal data class Hop(val report: Assessment, val headers: Headers? = null)
internal data class Inspection(val hops: List<Hop>, val outcome: Outcome)

/** Each hop gets a separate pool, no proxy, no authentication, no cookies, no automatic
 * redirects and no connection reuse. HTTP/1.1 HEAD uses OkHttp's bounded header reader.
 * Keep the hostname in the URL so platform chain and hostname verification both run.
 */
private fun head(url: HttpUrl, pinned: Dns): Headers {
    var sent = false
    val client = OkHttpClient.Builder()
        .dns(pinned).proxy(Proxy.NO_PROXY)
        .protocols(listOf(Protocol.HTTP_1_1))
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(6,TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            if (sent) throw IOException()
            sent = true
            chain.proceed(chain.request())
        }.build()
    val request = Request.Builder().url(url).head().header("Connection","close")
        .header("Accept-Encoding","identity").build()
    try {
        client.newCall(request).execute().use { response ->
            val cert = response.handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                ?: throw SSLException("Missing certificate")
            cert.checkValidity()
            val mime = response.header("Content-Type").orEmpty().substringBefore(';').lowercase()
            return Headers(response.code,cert.notAfter.time,response.headers("Location").singleOrNull(),
                response.header("Content-Disposition") != null ||
                    mime in setOf("application/octet-stream","application/vnd.android.package-archive",
                        "application/x-msdownload","application/javascript","application/x-sh"))
        }
    } finally { client.connectionPool.evictAll() }
}

internal class Inspector(
    private val engine: SecurityEngine,
    private val lookup: (String) -> List<InetAddress> = ::resolve,
    private val request: (HttpUrl,Dns) -> Headers = ::head
) {
    /** The caller must obtain consent before invoking this on an IO worker. */
    fun inspect(original: String, active: () -> Boolean = { true }): Inspection {
        val hops = mutableListOf<Hop>()
        val seen = mutableSetOf<String>()
        var current = original
        fun stop(reason: Outcome) = Inspection(hops.toList(),reason)
        try {
            while (active()) {
                val report = engine.analyze(current)
                hops.add(Hop(report))
                val url = report.target?.toHttpUrlOrNull() ?: return stop(Outcome.REFUSED)
                if (!url.isHttps) return stop(if (hops.size > 1) Outcome.DOWNGRADE else Outcome.REFUSED)
                if (url.port != 443 || Finding.IP in report.findings || report.domain?.base == null ||
                    url.host.substringAfterLast('.') in setOf("local","localhost","internal","lan","home","arpa","onion","invalid","test"))
                    return stop(Outcome.REFUSED)
                if (!seen.add(url.newBuilder().fragment(null).build().toString())) return stop(Outcome.LOOP)
                if (seen.size > 5) return stop(Outcome.LIMIT)
                val dns = pin(url.host,lookup(url.host))
                if (!active()) return stop(Outcome.UNKNOWN)
                val metadata = request(url,dns)
                hops[hops.lastIndex] = Hop(report,metadata)
                if (metadata.status in 200..299) return stop(Outcome.COMPLETE)
                if (metadata.status !in listOf(301,302,303,307,308)) return stop(Outcome.UNKNOWN)
                val location = metadata.location ?: return stop(Outcome.UNKNOWN)
                if (location.length > 8192 || '\\' in location) return stop(Outcome.REFUSED)
                val next = url.resolve(location) ?: return stop(Outcome.UNKNOWN)
                if (next.username.isNotEmpty() || next.password.isNotEmpty()) return stop(Outcome.REFUSED)
                current = next.toString()
            }
        } catch (_: SSLException) {
            return stop(Outcome.TLS_ERROR)
        } catch (_: java.security.cert.CertificateException) {
            return stop(Outcome.TLS_ERROR)
        } catch (_: Exception) {
            return stop(Outcome.UNKNOWN)
        }
        return stop(Outcome.UNKNOWN)
    }
}
