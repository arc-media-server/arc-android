package org.arcmediaserver.android.screenshots

import android.content.Context
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.core.app.ApplicationProvider
import coil3.EventListener
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.ArcApplication
import org.arcmediaserver.android.data.ArcApi
import org.arcmediaserver.android.data.ArcJson
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.SecretBox
import org.arcmediaserver.android.data.SessionStore
import org.junit.Assume.assumeTrue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The README pictures' session with the shared screenshot library (arc-media-server's
 * docs/SCREENSHOTS.md), for the TV's and the phone's live screenshot tests: the app's real
 * screens, the real [ArcApi] and Coil loading the real artwork, drawn by Robolectric.
 *
 * Skipped unless that library's server is running (`node tools/screenshots.mjs --serve` in
 * arc-media-server's web folder). ARC_SCREENSHOTS_URL picks another address: the shared library's
 * throwaway server only, never anyone's real Arc. It signs in with that server's household password
 * and picks Jordan, as the library's instructions say.
 */
class LiveLibrary(private val device: String) {
    val url: HttpUrl = (System.getenv("ARC_SCREENSHOTS_URL") ?: "http://127.0.0.1:18299").toHttpUrl()
    val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).build()
    val app: LiveApp get() = ApplicationProvider.getApplicationContext()

    /** Signs in, or skips the test when the library's server isn't running. */
    fun connect() {
        val up = runCatching {
            http.newCall(Request.Builder().url(url.resolve("api/v1/health")!!).build()).execute().use { it.isSuccessful }
        }.onFailure { println("screenshots: no screenshot server (${it.javaClass.simpleName})") }.getOrDefault(false)
        assumeTrue("start the shared screenshot library's server (node tools/screenshots.mjs --serve) to take these", up)
        val body = """{"password":"screenshots-only","device":"$device"}""".toRequestBody("application/json".toMediaType())
        val login = http.newCall(Request.Builder().url(url.resolve("api/v1/auth/login")!!).post(body).build()).execute().use {
            check(it.isSuccessful) { "sign-in answered ${it.code}: is this the shared screenshot library?" }
            it.body.string()
        }
        // Robolectric's native graphics must start on this thread: started first by Coil's
        // decoder thread, they abort the JVM ("Class not found: java/nio/FloatBuffer").
        android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))
        val session = app.container.session
        session.server = url
        session.token = ArcJson.decodeFromString(JsonObject.serializer(), login)["token"]!!.jsonPrimitive.content
        Loads.started.set(0)
        Loads.active.set(0)
        Loads.failed.set(0)
    }

    fun api(): ArcApi = ArcApi(url, http, token = { app.container.session.token }, log = ArcLog.Print)

    /** Jordan, the library's admin, as the app's profile picker does. */
    fun pickJordan() = runBlocking {
        val api = api()
        val jordan = api.authStatus().profiles.first { it.name == "Jordan" }
        api.chooseProfile(jordan.id, null)
    }

    /** A film or show of the shared library, found by its title. */
    fun find(title: String, kind: String): String = runBlocking {
        val api = api()
        api.libraries().filter { it.kind == kind }.firstNotNullOf { lib ->
            api.items(mapOf("library_id" to lib.id.toString(), "limit" to "200")).items.firstOrNull { it.title == title }
        }.id
    }

    /**
     * What the player's view model would load for [show]'s episode that is part-way through: the
     * episode, its season, the cast and Arc's answer to the playback request. Robolectric can't
     * play video, so the screenshots draw the player's controls over the episode's still, and the
     * timeline is the episode's running time and Arc's resume point (the library's file is a
     * ten-second clip).
     */
    fun playing(show: String): org.arcmediaserver.android.ui.player.PlayerUiState = runBlocking {
        val api = api()
        val showId = find(show, "shows")
        val seasons = api.seasons(showId)
        val resumed = seasons.seasons.flatMap { it.episodes }.first { it.userData?.positionMs ?: 0 > 0 }
        // The season list's copy of the episode (it has the numbers), the details' cast and the
        // show's title: Arc's GET /items/{id} doesn't yet give an episode its show's title or
        // its numbers, so the player would show the episode's title twice.
        val series = api.item(showId)
        val episode = resumed.copy(credits = api.item(resumed.id).credits, seriesTitle = resumed.seriesTitle ?: series.title)
        val caps = org.arcmediaserver.android.data.PlayerCaps(listOf("mp4", "mkv"), listOf("h264", "hevc"), listOf("aac", "ac3", "eac3"), 2160)
        val plan = api.startPlayback(episode.id, org.arcmediaserver.android.data.PlaybackRequest(caps, startMs = 0))
        plan.sessionId?.let { runCatching { api.stopTranscode(it) } }
        val cast = episode.credits.filter { it.role == "actor" }.ifEmpty { series.credits.filter { it.role == "actor" } }
        val list = org.arcmediaserver.android.data.episodesAround(seasons, episode.id, episode.seasonNumber)
        val duration = (episode.runtimeMin ?: 0) * 60_000L
        org.arcmediaserver.android.ui.player.PlayerUiState(
            item = episode, plan = plan, loading = false, playing = true,
            positionMs = episode.userData?.positionMs ?: 0, durationMs = duration,
            bufferedMs = minOf(duration, (episode.userData?.positionMs ?: 0) + 5 * 60_000L),
            cast = cast, episodes = list.episodes, next = list.episodes.getOrNull(list.episodes.indexOfFirst { it.id == episode.id } + 1),
        )
    }

    /**
     * Waits until [ready] says the screen's data is in and Coil has finished every picture it
     * asked for (no time is waited for its own sake).
     */
    fun settle(compose: ComposeContentTestRule, name: String, ready: () -> Boolean) {
        // Robolectric runs the main thread's work (the view models' results) only when idled.
        compose.waitUntil(60_000) {
            compose.waitForIdle()
            ready()
        }
        // Pictures start as the screen composes them, and a loaded one can bring more (a row
        // scrolled into place): settled when nothing is loading and nothing new started since.
        var seen = -1
        compose.waitUntil(90_000) {
            compose.waitForIdle()
            val now = Loads.started.get()
            val settled = Loads.active.get() == 0 && now == seen
            seen = now
            settled
        }
        compose.waitForIdle()
        println("screenshots: $name drew ${Loads.started.get()} pictures, ${Loads.failed.get()} failed")
    }
}

/** The app, with its sign-in kept in plain preferences (Robolectric has no Android Keystore). */
class LiveApp : ArcApplication() {
    override fun createContainer() = AppContainer(this, SessionStore(getSharedPreferences("arc", Context.MODE_PRIVATE), Plain))

    /** As the app's own loader, plus [Loads]; no crossfade, and software bitmaps for the JVM. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.mediaClient })) }
        .eventListener(Loads)
        .crossfade(false)
        .allowHardware(false)
        .build()

    private object Plain : SecretBox {
        override fun seal(plain: String) = plain
        override fun open(sealed: String) = sealed
    }
}

/** Coil's requests: how many have started, and how many are still loading. */
object Loads : EventListener() {
    val started = AtomicInteger()
    val active = AtomicInteger()
    val failed = AtomicInteger()
    override fun onStart(request: ImageRequest) {
        started.incrementAndGet()
        active.incrementAndGet()
    }
    override fun onSuccess(request: ImageRequest, result: SuccessResult) {
        active.decrementAndGet()
    }
    override fun onError(request: ImageRequest, result: ErrorResult) {
        failed.incrementAndGet()
        println("screenshots: an image failed (${result.throwable.javaClass.simpleName})")
        active.decrementAndGet()
    }
    override fun onCancel(request: ImageRequest) {
        active.decrementAndGet()
    }
}
