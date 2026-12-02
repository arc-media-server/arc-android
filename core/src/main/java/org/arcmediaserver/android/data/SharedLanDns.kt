package org.arcmediaserver.android.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Local connection details learned from the linked HTTPS server, never from the broker. */
internal data class SharedLanRoute(
    val origin: HttpUrl,
    val serverId: String,
    val proxyIp: String?,
    val directPin: String? = null,
    val directPort: Int? = null,
)

internal data class SharedLanNetwork(val id: Long, val hosts: List<String>)

/** Keeps the HTTPS origin for both routes, including certificate and hostname verification. */
internal class SharedLanDns(
    private val route: () -> SharedLanRoute?,
    private val network: () -> SharedLanNetwork?,
    private val publicDns: Dns = Dns.SYSTEM,
    private val verifyDirect: (SharedLanRoute, SharedLanNetwork, String) -> Boolean = { _, _, _ -> false },
    private val verify: (SharedLanRoute, String) -> Boolean = ::verifySharedLan,
) : Dns {
    private data class Probe(val route: SharedLanRoute, val networkId: Long, val candidate: String?)
    private data class Result(val probe: Probe, val address: InetAddress?, val checkedAt: Long)

    @Volatile private var discovered: Probe? = null
    private var result: Result? = null
    private val searchMutex = Mutex()
    private var lastSearch: Probe? = null

    override fun lookup(hostname: String): List<InetAddress> {
        val linked = route()?.takeIf { it.origin.host == hostname } ?: return publicDns.lookup(hostname)
        val lan = network() ?: return publicDns.lookup(hostname)
        val fallback = discovered?.takeIf { it.route == linked && it.networkId == lan.id }?.candidate
        val local = checkedAddress(linked, lan, fallback)
        if (local == null) return publicDns.lookup(hostname)
        val outside = try {
            publicDns.lookup(hostname)
        } catch (_: UnknownHostException) {
            emptyList()
        }
        return (listOf(local) + outside).distinct()
    }

    @Synchronized
    private fun checkedAddress(linked: SharedLanRoute, lan: SharedLanNetwork, fallback: String?): InetAddress? {
        val attempt = Probe(linked, lan.id, fallback)
        val now = System.nanoTime()
        result?.takeIf { it.probe == attempt && now - it.checkedAt < TimeUnit.SECONDS.toNanos(30) }
            ?.let { return it.address }
        val address = listOfNotNull(linked.proxyIp, fallback).distinct()
            .firstOrNull { it in lan.hosts && verify(linked, it) }
            ?.let(InetAddress::getByName)
        result = Result(attempt, address, System.nanoTime())
        return address
    }

    suspend fun search(): Boolean = searchMutex.withLock {
        val linked = route() ?: return false
        val lan = network() ?: return false
        val search = Probe(linked, lan.id, null)
        if (lastSearch == search || (linked.directPin == null && checkedAddress(linked, lan, null) != null)) return false
        lastSearch = search
        // Discovery only supplies an address. No credential goes to discovery or the TLS probe.
        val match = Discovery.scan(lan.hosts, lanProbeClient, port = linked.directPort ?: Discovery.PORT).firstOrNull { it.id == linked.serverId } ?: return false
        if (route() != linked || network()?.id != lan.id) return false
        val host = match.address.substringAfter("http://").substringBefore(':')
        if (verifyDirect(linked, lan, host)) return true
        if (checkedAddress(linked, lan, host) == null) return false
        discovered = Probe(linked, lan.id, host)
        return true
    }
}

private val lanProbeClient = OkHttpClient.Builder()
    .proxy(Proxy.NO_PROXY)
    .followRedirects(false)
    .followSslRedirects(false)
    .callTimeout(900, TimeUnit.MILLISECONDS)
    .retryOnConnectionFailure(false)
    .build()

private fun verifySharedLan(route: SharedLanRoute, ip: String): Boolean {
    val client = lanProbeClient.newBuilder().dns { hostname ->
        if (hostname == route.origin.host) listOf(InetAddress.getByName(ip)) else throw UnknownHostException(hostname)
    }.build()
    val url = route.origin.newBuilder().addPathSegments("api/v1/discover").build()
    return runCatching {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful || response.handshake == null) return false
            val source = response.body.source()
            if (source.request(4097)) return false
            val answer = ArcJson.decodeFromString(DiscoverAnswer.serializer(), source.readUtf8())
            answer.product == "arc" && answer.id == route.serverId
        }
    }.getOrDefault(false)
}
