package org.arcmediaserver.android.downloads

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.arcmediaserver.android.data.ArcApi
import org.arcmediaserver.android.data.ArcLog
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

/** Fetching one file of a download: resuming, starting again on a full answer, checking it. */
class AssetTransferTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private lateinit var api: ArcApi
    private val bytes = ByteArray(100) { (it * 7).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private val asset get() = LocalAsset("a1", LocalDownload.MEDIA, "/api/v1/downloads/d1/assets/a1", "video/mp4", bytes.size.toLong(), sha, file = "media.mp4")
    private lateinit var target: File
    private val part get() = File(target.path + ".part")

    @Before
    fun setUp() {
        server.start()
        api = ArcApi(server.url("/"), OkHttpClient(), token = { "secret-token" }, log = ArcLog.Print)
        target = File(tmp.root, "d/media.mp4")
    }

    @After
    fun tearDown() = server.close()

    private fun transfer() = AssetTransfer(open = { url, from -> api.openAsset(url, from) })

    private fun body(b: ByteArray) = Buffer().write(b)

    @Test
    fun `a whole file is fetched, checked and put in place`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(body(bytes)).build())
        assertEquals(TransferResult.Done, transfer().fetch(asset, target))
        assertArrayEquals(bytes, target.readBytes())
        assertFalse(part.exists())
        val req = server.takeRequest()
        assertEquals("/api/v1/downloads/d1/assets/a1", req.url.encodedPath)
        assertEquals("Bearer secret-token", req.headers["Authorization"])
        assertNull(req.headers["Range"])
    }

    @Test
    fun `a partial file carries on from where it stopped`() = runTest {
        target.parentFile!!.mkdirs()
        part.writeBytes(bytes.copyOfRange(0, 40))
        server.enqueue(MockResponse.Builder().code(206).setHeader("Content-Range", "bytes 40-99/100").body(body(bytes.copyOfRange(40, 100))).build())
        assertEquals(TransferResult.Done, transfer().fetch(asset, target))
        assertEquals("bytes=40-", server.takeRequest().headers["Range"])
        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun `a full answer to a resumed request replaces the partial file`() = runTest {
        target.parentFile!!.mkdirs()
        part.writeBytes(ByteArray(40) { 9 })
        server.enqueue(MockResponse.Builder().code(200).body(body(bytes)).build())
        assertEquals(TransferResult.Done, transfer().fetch(asset, target))
        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun `a range that starts elsewhere is not appended`() = runTest {
        target.parentFile!!.mkdirs()
        part.writeBytes(bytes.copyOfRange(0, 40))
        server.enqueue(MockResponse.Builder().code(206).setHeader("Content-Range", "bytes 50-99/100").body(body(bytes.copyOfRange(50, 100))).build())
        assertEquals(TransferResult.Retry(0), transfer().fetch(asset, target))
        assertFalse(part.exists())
    }

    @Test
    fun `asked past the end with the whole file here, it's checked and kept`() = runTest {
        target.parentFile!!.mkdirs()
        part.writeBytes(bytes)
        server.enqueue(MockResponse.Builder().code(416).setHeader("Content-Range", "bytes */100").body("{}").build())
        // The part is already the file's size: nothing is asked for.
        assertEquals(TransferResult.Done, transfer().fetch(asset, target))
        assertEquals(0, server.requestCount)
        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun `bytes that don't match Arc's digest are thrown away`() = runTest {
        val wrong = bytes.copyOf().also { it[5] = 0 }
        server.enqueue(MockResponse.Builder().code(200).body(body(wrong)).build())
        assertEquals(TransferResult.Mismatch, transfer().fetch(asset, target))
        assertFalse(target.exists())
        assertFalse(part.exists())
    }

    @Test
    fun `a short answer keeps what came and carries on`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(body(bytes.copyOfRange(0, 30))).build())
        assertEquals(TransferResult.Retry(0), transfer().fetch(asset, target))
        assertEquals(30, part.length())
        assertFalse(target.exists())
    }

    @Test
    fun `busy, gone and refused answers`() = runTest {
        server.enqueue(MockResponse.Builder().code(429).setHeader("Retry-After", "3").body("{}").build())
        assertEquals(TransferResult.Retry(3_000), transfer().fetch(asset, target))
        server.enqueue(MockResponse.Builder().code(409).body("{}").build())
        assertEquals(TransferResult.Stale, transfer().fetch(asset, target))
        server.enqueue(MockResponse.Builder().code(403).body("{}").build())
        assertEquals(TransferResult.Refused(403), transfer().fetch(asset, target))
        assertTrue(!target.exists())
    }
}
