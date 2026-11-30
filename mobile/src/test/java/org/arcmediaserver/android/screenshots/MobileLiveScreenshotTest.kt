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
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.browse.BrowseViewModel
import org.arcmediaserver.android.ui.browse.LibraryTab
import org.arcmediaserver.android.ui.browse.Section
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.details.DetailsViewModel
import org.arcmediaserver.android.ui.mobile.LibraryCallbacks
import org.arcmediaserver.android.ui.mobile.MobileCardMenuHost
import org.arcmediaserver.android.ui.mobile.MobileDetailsRoute
import org.arcmediaserver.android.ui.mobile.MobileLibrary
import org.arcmediaserver.android.ui.mobile.MobileScreens
import org.arcmediaserver.android.ui.mobile.MobileShell
import org.arcmediaserver.android.ui.mobile.MobileShellFrame
import org.arcmediaserver.android.ui.mobile.MobileTab
import org.arcmediaserver.android.ui.theme.ArcColors
import org.arcmediaserver.android.ui.theme.ArcMobileTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The README's phone and tablet pictures: the mobile interface's real screens against the shared
 * screenshot library, as [LiveLibrary] describes. The phone uses a 411x891dp Pixel-sized viewport
 * and the tablet uses a 1280x800dp landscape viewport.
 * Robolectric renders, not emulator or device captures. Skipped unless that library's server runs:
 *
 *     (in arc-media-server) cd web && node tools/screenshots.mjs --serve
 *     ./gradlew :mobile:recordRoborazziDebug --tests '*MobileLiveScreenshotTest*'
 *
 * It writes mobile/screenshots/readme-phone-*.png and readme-tablet-*.png.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-port-xxhdpi", application = LiveApp::class)
class MobileLiveScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val live = LiveLibrary("Arc for Android (screenshots)")
    private val app get() = live.app

    @Before
    fun connect() {
        live.connect()
        live.pickJordan()
    }

    /** Draws [content], waits for its data and pictures ([LiveLibrary.settle]), then saves it. */
    private fun shot(name: String, ready: () -> Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            ArcMobileTheme {
                Box(Modifier.fillMaxSize()) {
                    org.arcmediaserver.android.ui.theme.PageWash()
                    MobileScreens(app.container) { MobileCardMenuHost(app.container) { content() } }
                }
            }
        }
        live.settle(compose, name, ready)
        compose.onRoot().captureRoboImage("screenshots/readme-$name.png")
    }

    private fun BrowseViewModel.homeLoaded() = state.value.let { s -> s.frame is LoadState.Ready && s.rows.isNotEmpty() && s.rows.none { it.cards is LoadState.Loading } }

    @Test
    fun home() = home("phone-home")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletHome() = home("tablet-home")

    private fun home(name: String) {
        var vm: BrowseViewModel? = null
        shot(name, ready = { vm?.homeLoaded() == true }) {
            vm = arcViewModel { BrowseViewModel(it) }
            MobileShell(onOpen = {}, onPlay = { _, _, _ -> }, onPerson = {}, onAccount = {})
        }
    }

    @Test
    fun library() {
        val movies = runBlocking { live.api().libraries().first { it.kind == "movies" }.id }
        // The tabs as Home shows them: Downloads only when this profile may download.
        val downloads = runBlocking { app.container.downloads.checkAccess()?.any == true }
        var vm: BrowseViewModel? = null
        shot("phone-library", ready = { vm?.state?.value?.let { it.section == Section.Library(movies) && it.library is LoadState.Ready && it.libraryTab == LibraryTab.Titles } == true }) {
            val model = arcViewModel { BrowseViewModel(it) }
            vm = model
            LaunchedEffect(Unit) {
                model.state.first { it.frame is LoadState.Ready }
                model.show(Section.Library(movies))
                model.state.first { it.library is LoadState.Ready }
                model.showLibraryTab(LibraryTab.Titles)
            }
            val state by model.state.collectAsState()
            val profile = (state.frame as? LoadState.Ready)?.value?.profile
            MobileShellFrame(MobileTab.Libraries, onTab = {}, profile = profile, topBar = false, onAccount = {}, downloads = downloads) {
                if (state.section == Section.Library(movies)) {
                    MobileLibrary(
                        state,
                        LibraryCallbacks(
                            onBack = {}, onOpen = {}, onNeed = model::needTitles, onRetry = {}, onTab = model::showLibraryTab,
                            onQuery = model::setLibraryQuery, onRetryExtras = {}, onOpenFolder = {}, onFolderUp = {}, onOpenCollection = {},
                        ),
                    )
                }
            }
        }
    }

    private fun details(name: String, title: String, kind: String) {
        val id = live.find(title, kind)
        var vm: DetailsViewModel? = null
        // Ready once the page and its artwork's colours are in.
        shot(name, ready = { vm?.state?.value is LoadState.Ready && vm?.wash?.value != null }) {
            vm = arcViewModel { DetailsViewModel(it, id, null) }
            MobileDetailsRoute(itemId = id, episodeId = null, onBack = {}, onPlay = { _, _ -> }, onPlayQueued = { _, _ -> }, onOpen = {}, onPerson = {})
        }
    }

    @Test
    fun film() = details("phone-film", "Oppenheimer", "movies")

    @Test
    fun show() = details("phone-show", "Stranger Things", "shows")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletShow() = details("tablet-show", "Stranger Things", "shows")
}
