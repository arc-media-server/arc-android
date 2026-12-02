package org.arcmediaserver.android.data

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

private const val LAN_SUFFIX = ".arc-lan.invalid"

/** An address used only inside OkHttp to give a direct route its own TLS and pool identity. */
internal fun directLanUrl(origin: HttpUrl, ip: String, port: Int, pin: String): HttpUrl =
    origin.newBuilder().host(ip.replace('.', '-') + "-" + pin.take(32) + LAN_SUFFIX).port(port).build()

private fun directLanAddress(hostname: String): InetAddress? {
    val octets = hostname.removeSuffix(LAN_SUFFIX).substringBeforeLast('-').split('-').map { it.toIntOrNull() ?: return null }
    if (octets.size != 4 || octets.any { it !in 0..255 }) return null
    val address = octets.map { it.toByte() }.toByteArray()
    return address.takeIf(Discovery::isPrivate)?.let(InetAddress::getByAddress)
}

internal class DirectLanHttps(
    private val route: () -> SharedLanRoute?,
    private val network: () -> SharedLanNetwork?,
) : Interceptor {
    private data class Candidate(val route: SharedLanRoute, val networkId: Long, val ip: String)

    @Volatile private var candidate: Candidate? = null

    private val platformTrust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
        init(null as KeyStore?)
    }.trustManagers.filterIsInstance<X509TrustManager>().single()

    private fun matchesPin(cert: X509Certificate?): Boolean {
        val pin = route()?.directPin ?: return false
        // The private trust exception cannot authenticate a certificate for a public hostname.
        val names = cert?.subjectAlternativeNames ?: return false
        if (names.size != 1 || names.first() != listOf(2, "*" + LAN_SUFFIX)) return false
        val key = cert.publicKey.encoded ?: return false
        val digest = MessageDigest.getInstance("SHA-256").digest(key)
        val expected = pin.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return MessageDigest.isEqual(digest, expected)
    }

    private val trust = object : X509TrustManager {
        override fun getAcceptedIssuers() = platformTrust.acceptedIssuers
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            platformTrust.checkClientTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            try {
                platformTrust.checkServerTrusted(chain, authType)
            } catch (e: CertificateException) {
                val leaf = chain.firstOrNull()
                if (leaf == null || !matchesPin(leaf)) throw e
                leaf.checkValidity()
            }
        }
    }

    private val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
    private val defaultHostnameVerifier = OkHttpClient().hostnameVerifier

    fun configure(builder: OkHttpClient.Builder, upstreamDns: Dns): OkHttpClient.Builder {
        val proxy = ProxySelector.getDefault()
        return builder.sslSocketFactory(tls.socketFactory, trust)
            .hostnameVerifier { host, session ->
                defaultHostnameVerifier.verify(host, session) &&
                    (!host.endsWith(LAN_SUFFIX) || matchesPin(session.peerCertificates.firstOrNull() as? X509Certificate))
            }
            .dns { host ->
                if (host.endsWith(LAN_SUFFIX)) {
                    listOf(directLanAddress(host) ?: throw java.net.UnknownHostException(host))
                } else {
                    upstreamDns.lookup(host)
                }
            }
            .proxySelector(object : ProxySelector() {
                override fun select(uri: URI): List<Proxy> =
                    if (uri.host?.endsWith(LAN_SUFFIX) == true) listOf(Proxy.NO_PROXY)
                    else proxy?.select(uri) ?: listOf(Proxy.NO_PROXY)

                override fun connectFailed(uri: URI, address: SocketAddress, failure: IOException) {
                    proxy?.connectFailed(uri, address, failure)
                }
            })
            .addNetworkInterceptor { chain ->
                if (chain.request().url.host.endsWith(LAN_SUFFIX) && !chain.request().url.isHttps) {
                    throw IOException("Direct Arc connections require HTTPS")
                }
                chain.proceed(chain.request())
            }
    }

    private val probe by lazy {
        configure(OkHttpClient.Builder(), Dns.SYSTEM).followRedirects(false)
            .callTimeout(900, TimeUnit.MILLISECONDS).retryOnConnectionFailure(false).build()
    }

    fun verify(linked: SharedLanRoute, lan: SharedLanNetwork, ip: String): Boolean {
        val port = linked.directPort ?: return false
        val pin = linked.directPin ?: return false
        if (ip !in lan.hosts) return false
        val url = directLanUrl(linked.origin, ip, port, pin).newBuilder().addPathSegments("api/v1/discover").build()
        val verified = runCatching {
            probe.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body.source()
                if (!response.isSuccessful || body.request(4097)) return false
                val discovered = ArcJson.decodeFromString(DiscoverAnswer.serializer(), body.readUtf8())
                discovered.product == "arc" && discovered.id == linked.serverId
            }
        }.getOrDefault(false)
        if (!verified || route() != linked || network()?.id != lan.id) return false
        candidate = Candidate(linked, lan.id, ip)
        return true
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val linked = route() ?: return chain.proceed(request)
        val direct = candidate?.takeIf {
            val url = request.url
            it.route == linked && it.networkId == network()?.id &&
                url.scheme == linked.origin.scheme && url.host == linked.origin.host && url.port == linked.origin.port
        } ?: return chain.proceed(request)
        val port = linked.directPort ?: return chain.proceed(request)
        val pin = linked.directPin ?: return chain.proceed(request)
        val local = request.newBuilder().url(directLanUrl(request.url, direct.ip, port, pin)).build()
        return try {
            val response = chain.proceed(local)
            // Keep generated links and media redirects relative to Arc's saved origin.
            val finalRequest = response.request
            if (finalRequest.url.host != local.url.host || finalRequest.url.port != local.url.port) return response
            val canonical = finalRequest.url.newBuilder().host(request.url.host).port(request.url.port).build()
            response.newBuilder().request(finalRequest.newBuilder().url(canonical).build()).build()
        } catch (e: IOException) {
            if (candidate == direct) candidate = null
            if (chain.call().isCanceled() || (request.method != "GET" && request.method != "HEAD")) throw e
            chain.proceed(request)
        }
    }
}
