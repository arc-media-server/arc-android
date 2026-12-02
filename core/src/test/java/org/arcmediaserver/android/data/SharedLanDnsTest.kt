package org.arcmediaserver.android.data

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class SharedLanDnsTest {
    private val local = InetAddress.getByName("192.168.1.8")
    private val public = InetAddress.getByName("203.0.113.8")
    private val origin = "https://arc.example.test".toHttpUrl()
    private val linked = SharedLanRoute(origin, "server-fixture", local.hostAddress)
    private val network = SharedLanNetwork(1L, listOf("192.168.1.8"))

    @Test
    fun `prefer a verified LAN address and retain the public route`() {
        val dns = SharedLanDns({ linked }, { network }, Dns { listOf(public) }) { route, ip ->
            assertEquals(origin, route.origin)
            assertEquals(local.hostAddress, ip)
            true
        }
        assertEquals(listOf(local, public), dns.lookup(origin.host))
        assertEquals(listOf(public), dns.lookup("another.example.test"))
    }

    @Test
    fun `a moved device or a failed probe only uses the public address`() {
        var network = network
        var valid = true
        val dns = SharedLanDns({ linked }, { network }, Dns { listOf(public) }) { _, _ -> valid }
        assertEquals(listOf(local, public), dns.lookup(origin.host))
        valid = false
        network = network.copy(id = 2)
        assertEquals(listOf(public), dns.lookup(origin.host))
        network = SharedLanNetwork(3, listOf("10.0.0.5"))
        assertEquals(listOf(public), dns.lookup(origin.host))
    }

    @Test
    fun `verified LAN remains usable when public DNS is unavailable`() {
        val dns = SharedLanDns({ linked }, { network }, Dns { throw UnknownHostException(it) }) { _, _ -> true }
        assertEquals(listOf(local), dns.lookup(origin.host))
    }
}
