package org.arcmediaserver.android.data

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DirectLanHttpsTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun `preserve path and query while isolating different Arc keys in the connection pool`() {
        val public = "https://arc.example.test/api/v1/stream?id=2".toHttpUrl()
        val home = directLanUrl(public, "10.6.10.3", 8099, "a".repeat(64))
        val another = directLanUrl(public, "10.6.10.3", 8099, "b".repeat(64))

        assertEquals("https", home.scheme)
        assertEquals(8099, home.port)
        assertEquals(public.encodedPath, home.encodedPath)
        assertEquals(public.encodedQuery, home.encodedQuery)
        assertNotEquals(home.host, another.host)
    }
    @Test
    fun `TLS probe requires the linked key and server ID before routing requests`() {
        val address = NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }.firstOrNull { Discovery.isPrivate(it.address) }
        assumeNotNull(address)
        val ip = requireNotNull(address).hostAddress!!
        val keys = fixtureKeyStore()
        val leaf = keys.getCertificate("arc") as X509Certificate
        val pin = MessageDigest.getInstance("SHA-256").digest(leaf.publicKey.encoded)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keys, fixturePassword.toCharArray())
        }
        val tls = SSLContext.getInstance("TLS").apply { init(keyManagers.keyManagers, null, null) }
        val server = HttpsServer.create(InetSocketAddress(address, 0), 0)
        server.httpsConfigurator = HttpsConfigurator(tls)
        server.createContext("/api/v1/discover") { request ->
            val body = """{"product":"arc","id":"fixture"}""".encodeToByteArray()
            request.sendResponseHeaders(200, body.size.toLong())
            request.responseBody.use { it.write(body) }
        }
        server.createContext("/play") { request ->
            request.responseHeaders.add("Location", "/stream")
            request.sendResponseHeaders(302, -1)
            request.close()
        }
        server.createContext("/stream") { request ->
            val body = request.requestHeaders.getFirst("Authorization").orEmpty().encodeToByteArray()
            request.sendResponseHeaders(200, body.size.toLong())
            request.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val origin = "https://arc.example.test".toHttpUrl()
            val network = SharedLanNetwork(1L, listOf(ip))
            val correct = SharedLanRoute(origin, "fixture", null, pin, server.address.port)
            var route = correct.copy(directPin = "0".repeat(64))
            val direct = DirectLanHttps({ route }, { network.id })
            assertFalse(direct.verify(route, network, ip))
            route = correct.copy(serverId = "another-server")
            assertFalse(direct.verify(route, network, ip))
            route = correct
            assertTrue(direct.verify(route, network, ip))
            val client = direct.configure(OkHttpClient.Builder(), Dns.SYSTEM)
                .addInterceptor(direct).callTimeout(3, TimeUnit.SECONDS).build()
            val request = Request.Builder().url(origin.resolve("/play")!!)
                .header("Authorization", "Bearer fixture").build()
            client.newCall(request).execute().use { response ->
                assertEquals("Bearer fixture", response.body.string())
                assertEquals(origin.resolve("/stream"), response.request.url)
            }
        } finally {
            server.stop(0)
        }
    }

    private fun fixtureKeyStore(): KeyStore {
        val file = File(temporary.root, "fixture.p12")
        val keytool = File(System.getProperty("java.home"), "bin/keytool")
        val process = ProcessBuilder(
            keytool.path, "-genkeypair", "-alias", "arc", "-keyalg", "EC", "-groupname", "secp256r1",
            "-dname", "CN=Arc LAN Fixture", "-ext", "SAN=dns:*.arc-lan.invalid", "-validity", "2",
            "-storetype", "PKCS12", "-keystore", file.path, "-storepass", fixturePassword, "-noprompt",
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        check(process.waitFor() == 0) { output }
        return KeyStore.getInstance("PKCS12").apply {
            file.inputStream().use { load(it, fixturePassword.toCharArray()) }
        }
    }

    private companion object {
        const val fixturePassword = "fixture-only"
    }
}
