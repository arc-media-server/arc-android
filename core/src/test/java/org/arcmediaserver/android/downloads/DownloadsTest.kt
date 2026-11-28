package org.arcmediaserver.android.downloads

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.arcmediaserver.android.data.ArcApi
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.DownloadQuality
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.MediaFile
import org.arcmediaserver.android.data.MediaStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest
import java.util.Collections

/** Downloads end to end against a stand-in Arc: asking, waiting, fetching, checking, letting go. */
class DownloadsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val media = ByteArray(5_000) { (it % 251).toByte() }
    private val caption = "1\n00:00:01,000 --> 00:00:02,000\nHello\n".toByteArray()
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private val requests = Collections.synchronizedList(mutableListOf<String>())
    private var polls = 0
    private var created: String? = null
    private var createStatus = 201
    private var finalState = "ready"
    private var profile: String? = "p1"
    private var free = Long.MAX_VALUE
    private lateinit var downloads: Downloads
    private lateinit var store: DownloadStore

    private val movie = Item(id = "m1", kind = "movie", title = "Big Buck Bunny", year = 2008)
    private val file = MediaFile(id = 42, durationMs = 596_000, size = 5_000, bitrate = 20_000_000, streams = listOf(MediaStream(kind = "video", height = 2160)))

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                requests += "${request.method} $path"
                fun json(code: Int, body: String) = MockResponse.Builder().code(code).body(body).build()
                return when {
                    request.method == "POST" && path == "/api/v1/downloads" -> {
                        created = request.body?.utf8()
                        if (createStatus != 201) json(createStatus, """{"error":"no"}""")
                        else json(201, """{"id":"d1","item_id":"m1","file_id":42,"mode":"converted","quality":"720p","state":"preparing","size":0,"progress_percent":10}""")
                    }
                    request.method == "GET" && path == "/api/v1/downloads/d1" -> {
                        polls++
                        if (polls < 3) json(200, """{"id":"d1","state":"preparing","progress_percent":${polls * 40}}""")
                        else json(200, """{"id":"d1","state":"$finalState","reason_code":"encoder_failed","size":5000,"sha256":"${sha(media)}"}""")
                    }
                    path == "/api/v1/downloads/d1/manifest" -> json(200, """{"download_id":"d1","revision":"r1","server_id":"s1","profile_id":"p1","mode":"converted","quality":"720p",
                        "item":{"id":"m1","kind":"movie","title":"Big Buck Bunny","year":2008,"duration_ms":596000,"container":"mp4"},
                        "assets":[{"id":"r1","role":"media","url":"/api/v1/downloads/d1/assets/r1","media_type":"video/mp4","size":5000,"sha256":"${sha(media)}"},
                                  {"id":"c1","role":"subtitle","url":"/api/v1/downloads/d1/assets/c1","media_type":"application/x-subrip","size":${caption.size},"sha256":"${sha(caption)}","language":"en"}],
                        "unavailable":[]}""")
                    path == "/api/v1/downloads/d1/assets/r1" -> MockResponse.Builder().code(200).body(Buffer().write(media)).build()
                    path == "/api/v1/downloads/d1/assets/c1" -> MockResponse.Builder().code(200).body(Buffer().write(caption)).build()
                    request.method == "DELETE" && path == "/api/v1/downloads/d1" -> MockResponse.Builder().code(204).build()
                    else -> json(404, """{"error":"not found"}""")
                }
            }
        }
        server.start()
        val api = ArcApi(server.url("/"), OkHttpClient(), token = { "secret-token" }, log = ArcLog.Print)
        store = DownloadStore(tmp.root.resolve("downloads"), log = ArcLog.Print)
        downloads = Downloads(store, { api }, scope, current = { "http://arc.test/" to profile }, freeBytes = { free }, log = ArcLog.Print, pollMs = listOf(10))
        downloads.start()
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun waitFor(test: (LocalDownload) -> Boolean): LocalDownload = runBlocking {
        withTimeout(10_000) { downloads.all.first { list -> list.any(test) } }.first(test)
    }

    @Test
    fun `a download is asked for, waited on, fetched, checked, kept and let go`() {
        val d = downloads.add(movie, file, "720p")!!
        val done = waitFor { it.state == DownloadState.Available }
        assertTrue(created!!.contains(""""mode":"converted""""))
        assertTrue(created!!.contains(""""quality":"720p""""))
        assertTrue(created!!.contains(""""idempotency_key":"${d.key}""""))
        assertArrayEquals(media, store.file(done, done.media!!).readBytes())
        assertEquals(caption.size.toLong(), store.file(done, done.assets.first { it.role == LocalDownload.SUBTITLE }).length())
        assertEquals(done.bytesTotal, done.bytesDone)
        assertEquals("Big Buck Bunny", done.title)
        runBlocking { withTimeout(5_000) { while ("DELETE /api/v1/downloads/d1" !in requests) kotlinx.coroutines.delay(10) } }
        // Kept across a restart of the app.
        val again = DownloadStore(store.root, log = ArcLog.Print).get(d.key)!!
        assertEquals(DownloadState.Available, again.state)
        assertEquals(2, again.assets.count { it.done })
    }

    @Test
    fun `asking twice for the same title keeps one download`() {
        val first = downloads.add(movie, file, null)!!
        val second = downloads.add(movie, file, "720p")!!
        assertEquals(first.key, second.key)
        assertEquals(1, downloads.mine().size)
    }

    @Test
    fun `Arc failing to prepare it shows why`() {
        finalState = "failed"
        downloads.add(movie, file, "720p")
        val failed = waitFor { it.state == DownloadState.Failed }
        assertEquals("encoder_failed", failed.problem)
    }

    @Test
    fun `a file Arc won't download fails as not downloadable`() {
        createStatus = 422
        downloads.add(movie, file, null)
        assertEquals("not_downloadable", waitFor { it.state == DownloadState.Failed }.problem)
    }

    @Test
    fun `no room on the phone fails before fetching`() {
        free = 1_000
        downloads.add(movie, file, null)
        assertEquals("no_space", waitFor { it.state == DownloadState.Failed }.problem)
        assertTrue(requests.none { it.contains("/assets/") })
    }

    @Test
    fun `another profile's downloads are neither shown nor worked on`() {
        downloads.add(movie, file, null)
        profile = "p2"
        downloads.kick(stopRunning = true)
        assertTrue(downloads.mine().isEmpty())
        assertNull(downloads.of("m1"))
        profile = null
        assertNull(downloads.add(movie, file, null))
    }

    @Test
    fun `Download Quality asks for a smaller copy only when it is smaller`() {
        val presets = listOf(DownloadQuality("1080p", 1080, 8000), DownloadQuality("720p", 720, 4000))
        assertEquals("720p", Downloads.qualityFor("720p", presets, converted = true, file))
        assertNull(Downloads.qualityFor("original", presets, converted = true, file))
        assertNull(Downloads.qualityFor("720p", presets, converted = false, file))
        val small = MediaFile(id = 1, bitrate = 2_000_000, streams = listOf(MediaStream(kind = "video", height = 480)))
        assertNull(Downloads.qualityFor("720p", presets, converted = true, small))
    }
}
