package org.arcmediaserver.android.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.Request
import org.junit.Assume.assumeTrue
import kotlinx.serialization.json.jsonPrimitive
import org.arcmediaserver.android.data.ArcApi
import org.arcmediaserver.android.data.ArcJson
import org.arcmediaserver.android.ui.ArcScreens
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.browse.BrowseRoute
import org.arcmediaserver.android.ui.browse.BrowseViewModel
import org.arcmediaserver.android.ui.browse.LibraryTab
import org.arcmediaserver.android.ui.browse.Section
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.details.DetailsRoute
import org.arcmediaserver.android.ui.details.DetailsViewModel
import org.arcmediaserver.android.ui.profiles.ProfilesRoute
import org.arcmediaserver.android.ui.profiles.ProfilesViewModel
import org.arcmediaserver.android.ui.search.SearchViewModel
import org.arcmediaserver.android.ui.theme.ArcColors
import org.arcmediaserver.android.ui.theme.ArcTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The README pictures: the app's real screens (its routes and view models, the real [ArcApi] and
 * Coil loading the real artwork), drawn by Robolectric at a TV's 1920x1080, against the shared
 * screenshot library (arc-media-server's docs/SCREENSHOTS.md). Not an emulator or a device: the
 * pictures are what these screens draw on the JVM.
 *
 * Skipped unless that library's server is running, so ordinary test runs don't change:
 *
 *     (in arc-media-server) cd web && node tools/screenshots.mjs --serve
 *     ./gradlew recordRoborazziDebug --tests '*LiveScreenshotTest*'
 *
 * It writes tv/screenshots/readme-*.png. The session is [LiveLibrary]'s.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-land-television-xhdpi", application = LiveApp::class)
class LiveScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val live = LiveLibrary("Arc for Android TV (screenshots)")
    private val app get() = live.app
    private val url get() = live.url
    private val http get() = live.http

    @Before
    fun connect() = live.connect()

    private fun api(): ArcApi = live.api()

    private fun pickJordan() = live.pickJordan()

    /** Draws [content], waits for its data and pictures ([LiveLibrary.settle]), then saves it. */
    private fun shot(name: String, ready: () -> Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            ArcTheme { Box(Modifier.fillMaxSize()) { org.arcmediaserver.android.ui.theme.PageWash(); ArcScreens(app.container) { content() } } }
        }
        live.settle(compose, name, ready)
        compose.onRoot().captureRoboImage("screenshots/readme-$name.png")
    }

    @Test
    fun profiles() {
        var vm: ProfilesViewModel? = null
        shot("profiles", ready = { vm?.state?.value?.profiles is LoadState.Ready }) {
            vm = arcViewModel { ProfilesViewModel(it) }
            ProfilesRoute(onChosen = {}, onSignedOut = {})
        }
    }

    private fun browse(name: String, section: Section? = null, tab: LibraryTab? = null, ready: (BrowseViewModel) -> Boolean) {
        var vm: BrowseViewModel? = null
        shot(name, ready = { vm?.let(ready) == true }) {
            val model = arcViewModel { BrowseViewModel(it) }
            vm = model
            LaunchedEffect(Unit) {
                model.state.first { it.frame is LoadState.Ready }
                section?.let(model::show)
                if (tab != null) {
                    model.state.first { it.library is LoadState.Ready }
                    model.showLibraryTab(tab)
                }
            }
            val loaded by model.state.collectAsState()
            // Home is drawn once its rows are in. Drawn while they arrive, the render can end up
            // scrolled past the hero (rows landing out of order; not seen on a device).
            if (section != null || (loaded.rows.isNotEmpty() && model.homeLoaded())) BrowseRoute(onOpen = {}, onPerson = {}, onSwitchProfile = {}, onSignedOut = {})
        }
    }

    private fun BrowseViewModel.homeLoaded() = state.value.let { s -> s.frame is LoadState.Ready && s.rows.isNotEmpty() && s.rows.none { it.cards is LoadState.Loading } }

    @Test
    fun home() {
        pickJordan()
        browse("home") { it.homeLoaded() }
    }

    /** Jordan picked, then the Movies library's id. */
    private fun moviesId(): Long {
        pickJordan()
        return runBlocking { api().libraries().first { it.kind == "movies" }.id }
    }

    @Test
    fun libraryRecommended() {
        val movies = moviesId()
        browse("library-recommended", Section.Library(movies)) { vm ->
            val s = vm.state.value
            s.section == Section.Library(movies) && s.library is LoadState.Ready && s.libraryExtras.recommended !is LoadState.Loading
        }
    }

    @Test
    fun library() {
        val movies = moviesId()
        browse("library", Section.Library(movies), LibraryTab.Titles) { vm ->
            val s = vm.state.value
            s.section == Section.Library(movies) && s.library is LoadState.Ready && s.libraryTab == LibraryTab.Titles
        }
    }

    @Test
    fun settings() {
        pickJordan()
        browse("settings", Section.Settings) { it.state.value.section == Section.Settings }
    }

    @Test
    fun search() {
        pickJordan()
        var browse: BrowseViewModel? = null
        var search: SearchViewModel? = null
        shot("search", ready = { search?.state?.value?.let { it.query == "Dune" && !it.searching && it.sections.isNotEmpty() } == true && browse?.state?.value?.section == Section.Search }) {
            val model = arcViewModel { BrowseViewModel(it) }
            val find = arcViewModel { SearchViewModel(it) }
            browse = model
            search = find
            LaunchedEffect(Unit) {
                model.state.first { it.frame is LoadState.Ready }
                model.show(Section.Search)
                find.type("Dune")
            }
            BrowseRoute(onOpen = {}, onPerson = {}, onSwitchProfile = {}, onSignedOut = {})
        }
    }

    private fun featured(title: String, kind: String): String = live.find(title, kind)

    private fun details(name: String, title: String, kind: String) {
        pickJordan()
        val id = featured(title, kind)
        var vm: DetailsViewModel? = null
        shot(name, ready = { vm?.state?.value is LoadState.Ready }) {
            vm = arcViewModel { DetailsViewModel(it, id) }
            DetailsRoute(itemId = id, onPlay = { _, _ -> }, onOpen = {})
        }
    }

    @Test
    fun movie() = details("movie", "Dune: Part Two", "movies")

    @Test
    fun show() = details("show-episodes", "Breaking Bad", "shows")

    @Test
    fun signIn() {
        var vm: org.arcmediaserver.android.ui.signin.SignInViewModel? = null
        shot("sign-in", ready = { vm?.state?.value?.code != null }) {
            vm = arcViewModel { org.arcmediaserver.android.ui.signin.SignInViewModel(it) }
            org.arcmediaserver.android.ui.signin.SignInRoute(onSignedIn = {}, onChangeServer = {})
        }
    }

    /** The player's real controls over the episode's still ([LiveLibrary.playing]). */
    private fun player(name: String, tab: org.arcmediaserver.android.playback.PlayerOsd.Tab?) {
        pickJordan()
        val state = live.playing("Breaking Bad")
        shot(name, ready = { true }) {
            Box(Modifier.fillMaxSize()) {
                coil3.compose.AsyncImage(
                    model = org.arcmediaserver.android.ui.components.LocalImageUrl.current(state.item!!.images!!.primary!!),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
                org.arcmediaserver.android.ui.player.PlayerControls(
                    state = state, visible = true, scrubMs = null,
                    initialTab = tab,
                    onPlayPause = {}, onBack10 = {}, onForward10 = {}, onScrub = {}, onSkip = {}, onNext = {}, onMenu = {}, onClose = {},
                )
            }
        }
    }

    @Test
    fun playerControls() = player("player", null)

    @Test
    fun playerEpisodes() = player("player-card-episodes", org.arcmediaserver.android.playback.PlayerOsd.Tab.Episodes)

    /**
     * Records the answers the other screenshot tests draw ([Fixtures]) into
     * testing/src/main/resources/screenshot-library/: the films, Breaking Bad with its first two seasons
     * (Arc's Show Missing Episodes listing) and its specials, Dune: Part Two's details, its lead actor's
     * page and the profiles. Only when
     * ARC_SCREENSHOTS_RECORD=1, since it rewrites files in git. Files and stream addresses are
     * left out; artwork addresses are paths on the server, never its address, and no token is in
     * any answer.
     */
    @Test
    fun recordFixtures() {
        assumeTrue("set ARC_SCREENSHOTS_RECORD=1 to record the fixtures", System.getenv("ARC_SCREENSHOTS_RECORD") == "1")
        pickJordan()
        val dir = java.io.File("../testing/src/main/resources/screenshot-library").apply { mkdirs() }
        fun get(path: String): kotlinx.serialization.json.JsonElement {
            val req = Request.Builder().url(url.resolve("api/v1/$path")!!).header("Authorization", "Bearer ${app.container.session.token}").build()
            val body = http.newCall(req).execute().use { check(it.isSuccessful) { "$path answered ${it.code}" }; it.body.string() }
            return ArcJson.parseToJsonElement(body)
        }
        fun clean(e: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement = when (e) {
            is JsonObject -> JsonObject(e.filterKeys { it !in setOf("files", "stream_url", "path") }.mapValues { clean(it.value) })
            is kotlinx.serialization.json.JsonArray -> kotlinx.serialization.json.JsonArray(e.map(::clean))
            else -> e
        }
        val pretty = kotlinx.serialization.json.Json { prettyPrint = true }
        fun save(name: String, e: kotlinx.serialization.json.JsonElement) {
            val text = pretty.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), clean(e)) + "\n"
            check(!text.contains(url.host) && !text.contains(app.container.session.token!!)) { "$name holds the server's address or token" }
            java.io.File(dir, "$name.json").writeText(text)
        }
        val movies = runBlocking { api().libraries().first { it.kind == "movies" } }
        save("movies", get("items?library_id=${movies.id}&kind=movie&sort=title&limit=200"))
        val show = featured("Breaking Bad", "shows")
        save("show", get("items/$show"))
        // Seasons 1 and 2 and the specials are enough for the tests (the library has Season 1's files).
        save("seasons", (get("series/$show/seasons?missing=1") as JsonObject).let { all ->
            JsonObject(all + ("seasons" to kotlinx.serialization.json.JsonArray((all["seasons"] as kotlinx.serialization.json.JsonArray).filter {
                (it as JsonObject)["season_number"]!!.jsonPrimitive.content in setOf("0", "1", "2")
            })))
        })
        val dune = get("items/${featured("Dune: Part Two", "movies")}")
        save("dune", dune)
        val lead = ((dune as JsonObject)["credits"] as kotlinx.serialization.json.JsonArray).first()
        save("person", get("people/${(lead as JsonObject)["person_id"]!!.jsonPrimitive.content}"))
        save("profiles", get("auth/status").let { (it as JsonObject)["profiles"]!! })
    }
}
