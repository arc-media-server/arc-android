package org.arcmediaserver.android.screenshots

import org.arcmediaserver.android.ui.mobile.PhonePrerollSkip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.github.takahirom.roborazzi.captureRoboImage
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.ui.browse.BrowseUiState
import org.arcmediaserver.android.ui.browse.LibraryPage
import org.arcmediaserver.android.ui.browse.Section
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.details.Details
import org.arcmediaserver.android.ui.mobile.Controls
import org.arcmediaserver.android.ui.mobile.MobileDetailsScreen
import org.arcmediaserver.android.ui.mobile.MobileHomeContent
import org.arcmediaserver.android.ui.mobile.MobileLibrary
import org.arcmediaserver.android.ui.mobile.LibraryCallbacks
import org.arcmediaserver.android.ui.mobile.SortChoices
import org.arcmediaserver.android.ui.mobile.FilterChoices
import org.arcmediaserver.android.ui.mobile.SheetBody
import org.arcmediaserver.android.ui.mobile.MenuEntries
import org.arcmediaserver.android.ui.mobile.PlaylistList
import org.arcmediaserver.android.ui.mobile.PlayerSheetPage
import org.arcmediaserver.android.ui.mobile.RatingList
import org.arcmediaserver.android.ui.mobile.VersionList
import org.arcmediaserver.android.ui.mobile.MobilePlaylists
import org.arcmediaserver.android.ui.mobile.MobileTitlesPage
import org.arcmediaserver.android.ui.details.titleMenuEntries
import org.arcmediaserver.android.ui.browse.LibraryTab
import org.arcmediaserver.android.ui.browse.LibraryQuery
import org.arcmediaserver.android.ui.browse.LibraryExtras
import org.arcmediaserver.android.ui.browse.FilterKind
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.arcmediaserver.android.ui.mobile.MobilePersonScreen
import org.arcmediaserver.android.ui.mobile.MobileProfilesScreen
import org.arcmediaserver.android.ui.mobile.MobileSearch
import org.arcmediaserver.android.ui.mobile.MobileServerScreen
import org.arcmediaserver.android.ui.mobile.MobileSettingsScreen
import org.arcmediaserver.android.ui.mobile.MobileShellFrame
import org.arcmediaserver.android.ui.mobile.MobileSignInRoute
import org.arcmediaserver.android.ui.mobile.MobileTab
import org.arcmediaserver.android.ui.player.PlayerUiState
import org.arcmediaserver.android.ui.profiles.ProfilesUiState
import org.arcmediaserver.android.ui.search.SearchUiState
import org.arcmediaserver.android.ui.search.searchSections
import org.arcmediaserver.android.ui.server.ServerUiState
import org.arcmediaserver.android.ui.settings.SettingsUiState
import org.arcmediaserver.android.ui.theme.ArcColors
import org.arcmediaserver.android.ui.theme.ArcMobileTheme
import org.junit.Rule
import org.junit.Test
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import org.arcmediaserver.android.ui.player.PlayerMenu
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The phone and tablet interface on a 411x891dp phone (a Pixel's size) on the JVM, into
 * app/screenshots/phone-*.png (the tablet's into tablet-*.png): `./gradlew recordRoborazziDebug`.
 */
@OptIn(coil3.annotation.ExperimentalCoilApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-port-xxhdpi")
class MobileScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** The app's version on About and Settings: a library's test package has none of its own. */
    @org.junit.Before
    fun appVersion() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        org.robolectric.Shadows.shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).versionName = "0.1.0"
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides AsyncImagePreviewHandler { request -> Fixtures.image(request) },
            ) {
                // The app's root: Arc's grey blend behind every page (MainActivity).
                ArcMobileTheme { Box(Modifier.fillMaxSize()) { org.arcmediaserver.android.ui.theme.PageWash(); content() } }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    private val home = BrowseUiState(frame = LoadState.Ready(Fixtures.frame), rows = Fixtures.homeRows)

    @Test
    fun server() = shot("phone-server") {
        MobileServerScreen(
            ServerUiState(
                address = "192.168.1.20",
                found = listOf(org.arcmediaserver.android.data.FoundServer("s1", "Living room", "0.9.0", "http://192.168.1.20:8099")),
            ),
            onEdit = {}, onConnect = {}, onChoose = {}, onScan = {},
        )
    }

    @Test
    fun signIn() = shot("phone-sign-in") {
        MobileSignInRoute(onSignedIn = {}, onChangeServer = {})
    }

    @Test
    fun profiles() = shot("phone-profiles") {
        MobileProfilesScreen(ProfilesUiState(profiles = LoadState.Ready(Fixtures.profiles), serverName = "Living Room"), onChoose = {}, onRetry = {}, onDigit = {}, onDelete = {}, onCancelPin = {}, onSignOut = {})
    }

    @Test
    fun home() = shot("phone-home") {
        MobileShellFrame(MobileTab.Home, onTab = {}, profile = Fixtures.profiles[0], topBar = true, onAccount = {}) {
            MobileHomeContent(home, onCard = {}, onRetry = {}, onRetryRow = {})
        }
    }

    @Test
    fun watchlist() = shot("phone-watchlist") {
        MobileShellFrame(MobileTab.Watchlist, onTab = {}, profile = Fixtures.profiles[0], topBar = true, onAccount = {}) {
            org.arcmediaserver.android.ui.mobile.MobileWatchlist(home.copy(section = Section.Watchlist, watchlist = LoadState.Ready(Fixtures.movies + Fixtures.moreMovies)), onOpen = {}, onRetry = {})
        }
    }

    @Test
    fun library() = shot("phone-library") {
        MobileShellFrame(MobileTab.Libraries, onTab = {}, profile = Fixtures.profiles[0], topBar = false, onAccount = {}) {
            // The Library tab, sorted by Recently Added with one filter on.
            MobileLibrary(
                library(LibraryTab.Titles, LibraryPage.of(Fixtures.libraries[0], Fixtures.movies + Fixtures.moreMovies, query = LibraryQuery(sort = "added", unwatched = true))),
                callbacks,
            )
        }
    }

    private val callbacks = LibraryCallbacks({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private val collections = listOf(
        org.arcmediaserver.android.data.CollectionRef("c1", "Dune Collection", "auto", 2, org.arcmediaserver.android.data.Images(primary = "art:poster:Dune Collection")),
        org.arcmediaserver.android.data.CollectionRef("c2", "Spider-Man: Spider-Verse Collection", "auto", 2, org.arcmediaserver.android.data.Images(primary = "art:poster:Spider-Man: Spider-Verse Collection")),
    )

    private fun library(tab: LibraryTab, page: LibraryPage = LibraryPage.of(Fixtures.libraries[0], Fixtures.movies), extras: LibraryExtras = LibraryExtras(collections = LoadState.Ready(collections))) =
        home.copy(section = Section.Library(page.library.id), library = LoadState.Ready(page), libraryTab = tab, libraryExtras = extras)

    @Test
    fun libraryRecommended() = shot("phone-library-recommended") {
        MobileShellFrame(MobileTab.Libraries, onTab = {}, profile = Fixtures.profiles[0], topBar = false, onAccount = {}) {
            MobileLibrary(
                library(
                    LibraryTab.Recommended,
                    extras = LibraryExtras(
                        recommended = LoadState.Ready(
                            listOf(
                                org.arcmediaserver.android.data.RecommendedRow(type = "recently_added", items = Fixtures.movies),
                                org.arcmediaserver.android.data.RecommendedRow(type = "because_you_watched", name = "Dune: Part Two", items = Fixtures.movies.reversed()),
                                org.arcmediaserver.android.data.RecommendedRow(type = "top_rated", items = Fixtures.movies.drop(2)),
                            ),
                        ),
                        collections = LoadState.Ready(collections),
                    ),
                ),
                callbacks,
            )
        }
    }

    @Test
    fun libraryCollections() = shot("phone-library-collections") {
        MobileShellFrame(MobileTab.Libraries, onTab = {}, profile = Fixtures.profiles[0], topBar = false, onAccount = {}) {
            MobileLibrary(library(LibraryTab.Collections), callbacks)
        }
    }

    @Test
    fun libraryFolders() = shot("phone-library-folders") {
        // A home videos library's Folders tab, a folder down: the way down, two folders and a video.
        val video = Fixtures.movies[0].copy(id = "v1", kind = "movie", title = "Arrival day", year = 2024)
        val folders = org.arcmediaserver.android.data.FolderPage(
            path = "0/Holidays 2024",
            trail = listOf(org.arcmediaserver.android.data.FolderCrumb("Holidays 2024", "0/Holidays 2024")),
            folders = listOf(
                org.arcmediaserver.android.data.VideoFolder("Cornwall", "0/Holidays 2024/Cornwall", 1, cover = "art:still:Cornwall"),
                org.arcmediaserver.android.data.VideoFolder("Spain", "0/Holidays 2024/Spain", 12, cover = "art:still:Spain"),
            ),
            items = listOf(video),
        )
        MobileShellFrame(MobileTab.Libraries, onTab = {}, profile = Fixtures.profiles[0], topBar = false, onAccount = {}) {
            MobileLibrary(
                library(
                    LibraryTab.Folders,
                    LibraryPage.of(Fixtures.libraries[2], listOf(video)),
                    LibraryExtras(folderPath = "0/Holidays 2024", folders = LoadState.Ready(folders), collections = LoadState.Ready(emptyList())),
                ),
                callbacks,
            )
        }
    }

    /** A bottom sheet as it opens over the page (Robolectric can't capture a sheet's own window). */
    @Composable
    private fun Sheet(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth()
                    .background(ArcColors.Surface2, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .padding(top = 22.dp, bottom = 16.dp),
            ) { content() }
        }
    }

    @Test
    fun sortSheet() = shot("phone-sort-sheet") {
        Sheet { SortChoices(LibraryQuery(sort = "added"), onChoose = {}) }
    }

    private val mediaFacets = run {
        fun f(vararg v: String) = v.map { org.arcmediaserver.android.data.Facet(it, 3) }
        org.arcmediaserver.android.data.Facets(
            genres = f("Drama", "Science Fiction"), decades = f("2020", "2010"), resolutions = f("4k", "1080"),
            dynamicRanges = f("dolby_vision", "hdr10", "sdr"), videoCodecs = f("hevc"),
            audioCodecs = f("truehd", "eac3", "aac"), audioChannels = f("8", "6", "2"),
        )
    }

    @Test
    fun filterSheet() = shot("phone-filter-sheet") {
        // Each filter with what it's set to; one video format only, so Video Format isn't offered.
        Sheet { FilterChoices(LibraryQuery(watchState = "unstarted", dynamicRange = "dolby_vision", audioChannels = 8), mediaFacets, onChoose = {}) }
    }

    @Test
    fun filterValues() = shot("phone-filter-values") {
        Sheet { FilterChoices(LibraryQuery(dynamicRange = "dolby_vision"), mediaFacets, onChoose = {}, startOn = FilterKind.Hdr) }
    }

    @Test
    fun cardMenu() = shot("phone-card-menu") {
        // A long press on a film's card: the TV's card menu, as a bottom sheet.
        val item = Fixtures.movieWithFile
        Box(Modifier.fillMaxSize()) {
            MobileHomeContent(home, onCard = {}, onRetry = {}, onRetryRow = {})
            Sheet {
                SheetBody(item) {
                    MenuEntries(titleMenuEntries(item, onWatched = {}, onWatchlist = {}, onMediaInfo = {}, onQueue = {}, onAddToPlaylist = {}), onClose = {})
                }
            }
        }
    }

    @Test
    fun playlistSheet() = shot("phone-playlist-sheet") {
        val item = Fixtures.movieWithFile
        Sheet {
            SheetBody(item) {
                PlaylistList(
                    item,
                    LoadState.Ready(
                        listOf(
                            org.arcmediaserver.android.data.PlaylistInfo("p1", "Movie Night", count = 6),
                            org.arcmediaserver.android.data.PlaylistInfo("p2", "Unwatched 4K", count = 31, smartFilter = kotlinx.serialization.json.buildJsonObject { put("resolution", kotlinx.serialization.json.JsonPrimitive("4k")) }),
                            org.arcmediaserver.android.data.PlaylistInfo("p3", "Short List", count = 1),
                        ),
                    ),
                    onPick = {}, onRetry = {},
                )
            }
        }
    }

    @Test
    fun playlists() = shot("phone-playlists") {
        val posters = Fixtures.movies.take(4).mapNotNull { it.images?.primary }
        MobilePlaylists(
            LoadState.Ready(
                listOf(
                    org.arcmediaserver.android.data.PlaylistInfo("p1", "Movie Night", count = 6, durationMs = 46_140_000, images = posters),
                    org.arcmediaserver.android.data.PlaylistInfo("p2", "Short List", count = 1, images = posters.take(1)),
                ),
            ),
            onBack = {}, onOpen = {}, onRetry = {},
        )
    }

    @Test
    fun collection() = shot("phone-collection") {
        MobileTitlesPage(
            title = "Dune Collection",
            line = "2 titles",
            overview = "Denis Villeneuve's adaptation of Frank Herbert's novel, in two parts.",
            items = Fixtures.movies.take(3),
            landscape = false,
            empty = null,
            onBack = {}, onOpen = {}, onPlay = {},
        )
    }

    @Test
    fun search() = shot("phone-search") {
        MobileShellFrame(MobileTab.Search, onTab = {}, profile = Fixtures.profiles[0], topBar = true, onAccount = {}) {
            MobileSearch(SearchUiState(text = "the", query = "the", sections = searchSections(Fixtures.searchResults)), onType = {}, onCard = {}, onPerson = {}, onGenre = {})
        }
    }

    @Test
    fun film() = shot("phone-film") {
        MobileDetailsScreen(Details(Fixtures.movieWithFile), onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = null, onOpen = {}, onPerson = {}, onMore = {})
    }

    @Test
    fun show() = shot("phone-show") {
        MobileDetailsScreen(
            Details(Fixtures.show, Fixtures.seasons, next = Fixtures.seasons[0].episodes[2], initialSeason = 0),
            onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = {}, onOpen = {}, onPerson = {},
        )
    }

    @Test
    fun showWash() = shot("phone-show-wash") {
        // The page's colours from the artwork (the Apple app's wash).
        MobileDetailsScreen(
            Details(Fixtures.show, Fixtures.seasons, next = Fixtures.seasons[0].episodes[2], initialSeason = 0),
            onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = {}, onOpen = {}, onPerson = {},
            wash = org.arcmediaserver.android.ui.theme.ArtworkWash.colors(
                org.arcmediaserver.android.data.ArtworkPalette(true, org.arcmediaserver.android.data.PaletteColors("#a0522d", "#2f5d8a", "#5a3a1e", "#1c3350")),
            ),
        )
    }

    @Test
    fun showOnEpisode() = shot("phone-show-on-episode") {
        // Opened from an episode's card further into the season: the page scrolls to it.
        val ep = Fixtures.seasons[0].episodes.last()
        MobileDetailsScreen(
            Details(Fixtures.show, Fixtures.seasons, next = ep, focus = ep, initialSeason = 0),
            onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = {}, onOpen = {}, onPerson = {},
        )
    }

    // --- Downloads ---

    private fun dl(item: Item, key: String, state: org.arcmediaserver.android.downloads.DownloadState, done: Long = 0, total: Long = 0, percent: Int? = null, paused: Boolean = false, problem: String? = null, position: Long = 0) =
        org.arcmediaserver.android.downloads.LocalDownload(
            key = key, server = "http://192.168.1.20:8099/", profileId = "p1", itemId = item.id, fileId = 1, kind = item.kind, title = item.title, year = item.year,
            seriesTitle = item.seriesTitle, season = item.seasonNumber, episode = item.episodeNumber, durationMs = 5_400_000, state = state,
            bytesDone = done, bytesTotal = total, preparePercent = percent, paused = paused, problem = problem, positionMs = position, createdAt = 0,
        )

    private val gb = 1_000_000_000L
    private val episodes get() = Fixtures.seasons[0].episodes
    private val downloadList get() = listOf(
        dl(Fixtures.movies[1], "a", org.arcmediaserver.android.downloads.DownloadState.Downloading, done = (1.2 * gb).toLong(), total = (3.4 * gb).toLong()),
        dl(episodes[1], "b", org.arcmediaserver.android.downloads.DownloadState.Preparing, percent = 42),
        dl(episodes[2], "c", org.arcmediaserver.android.downloads.DownloadState.Queued),
        dl(Fixtures.movies[2], "d", org.arcmediaserver.android.downloads.DownloadState.Downloading, done = (0.4 * gb).toLong(), total = (1.8 * gb).toLong(), paused = true),
        dl(Fixtures.movies[3], "e", org.arcmediaserver.android.downloads.DownloadState.Failed, problem = "no_space"),
        dl(Fixtures.movies[0], "f", org.arcmediaserver.android.downloads.DownloadState.Available, done = (2.1 * gb).toLong(), total = (2.1 * gb).toLong(), position = 1_800_000),
        dl(episodes[0], "g", org.arcmediaserver.android.downloads.DownloadState.Available, done = (0.6 * gb).toLong(), total = (0.6 * gb).toLong()),
    )
    private val byId get() = (Fixtures.movies + episodes).associateBy { it.id }
    private val noActions = org.arcmediaserver.android.ui.mobile.DownloadActions({}, {}, {}, {}, {}, openDownloads = {})

    @Test
    fun downloads() = shot("phone-downloads") {
        org.arcmediaserver.android.ui.mobile.MobileDownloadsScreen(
            downloadList.map { d -> d to byId.getValue(d.itemId).copy(userData = org.arcmediaserver.android.data.UserData(positionMs = d.positionMs)) },
            free = 23_400_000_000, actions = noActions, onBack = {},
        )
    }

    @Test
    fun downloadsTab() = shot("phone-downloads-tab") {
        MobileShellFrame(MobileTab.Downloads, onTab = {}, profile = Fixtures.profiles[0], topBar = true, onAccount = {}, downloads = true) {
            org.arcmediaserver.android.ui.mobile.MobileDownloadsScreen(
                downloadList.map { d -> d to byId.getValue(d.itemId).copy(userData = org.arcmediaserver.android.data.UserData(positionMs = d.positionMs)) },
                free = 23_400_000_000, actions = noActions, onBack = null,
            )
        }
    }

    @Test
    fun downloadsEmpty() = shot("phone-downloads-empty") {
        org.arcmediaserver.android.ui.mobile.MobileDownloadsScreen(emptyList(), free = 23_400_000_000, actions = noActions, onBack = {})
    }

    @Test
    fun downloadSheet() = shot("phone-download-sheet") {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().background(ArcColors.Surface).padding(top = 24.dp)) {
                org.arcmediaserver.android.ui.mobile.DownloadSheetBody(downloadList[0], noActions, onDismiss = {})
            }
        }
    }

    private fun detailsDownloads(list: List<org.arcmediaserver.android.downloads.LocalDownload>) =
        org.arcmediaserver.android.ui.mobile.DetailsDownloads(of = { id -> list.firstOrNull { it.itemId == id } }, canDownload = true, onDownload = {}, onSeason = {}, onOpen = {})

    @Test
    fun filmDownloading() = shot("phone-film-downloading") {
        val d = dl(Fixtures.movieWithFile, "x", org.arcmediaserver.android.downloads.DownloadState.Downloading, done = (2.1 * gb).toLong(), total = (3.4 * gb).toLong())
        MobileDetailsScreen(Details(Fixtures.movieWithFile), onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = null, onOpen = {}, onPerson = {}, onMore = {}, downloads = detailsDownloads(listOf(d)))
    }

    @Test
    fun showDownloads() = shot("phone-show-downloads") {
        val list = listOf(
            dl(episodes[0], "a", org.arcmediaserver.android.downloads.DownloadState.Available, total = gb, done = gb),
            dl(episodes[1], "b", org.arcmediaserver.android.downloads.DownloadState.Downloading, done = gb / 3, total = gb),
            dl(episodes[2], "c", org.arcmediaserver.android.downloads.DownloadState.Queued),
        )
        val ep = episodes[1]
        MobileDetailsScreen(
            Details(Fixtures.show, Fixtures.seasons, next = ep, focus = ep, initialSeason = 0),
            onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = {}, onOpen = {}, onPerson = {},
            downloads = detailsDownloads(list),
        )
    }

    @Test
    fun settingsDownloads() = shot("phone-settings-downloads") {
        MobileSettingsScreen(
            SettingsUiState(
                prefs = LoadState.Ready(org.arcmediaserver.android.data.Prefs()),
                serverName = "Living Room",
                profile = Fixtures.profiles[0],
                address = "http://192.168.1.20:8099",
                health = org.arcmediaserver.android.data.Health("Living Room", "0.9.0", 1),
            ),
            onBack = {}, onChange = { _, _, _ -> }, onRetry = {}, onSwitchProfile = {}, onSwitchServer = {}, onSignOut = {},
            download = org.arcmediaserver.android.ui.mobile.DownloadSettings(
                "720p",
                listOf(org.arcmediaserver.android.data.DownloadQuality("1080p", 1080, 8000), org.arcmediaserver.android.data.DownloadQuality("720p", 720, 4000), org.arcmediaserver.android.data.DownloadQuality("480p", 480, 1500)),
            ) {},
        )
    }

    @Test
    fun person() = shot("phone-person") {
        MobilePersonScreen(Fixtures.person, onOpen = {})
    }

    @Test
    fun settings() = shot("phone-settings") {
        MobileSettingsScreen(
            SettingsUiState(
                prefs = LoadState.Ready(org.arcmediaserver.android.data.Prefs()),
                serverName = "Living Room",
                profile = Fixtures.profiles[0],
                address = "http://192.168.1.20:8099",
                health = org.arcmediaserver.android.data.Health("Living Room", "0.9.0", 1),
            ),
            onBack = {}, onChange = { _, _, _ -> }, onRetry = {}, onSwitchProfile = {}, onSwitchServer = {}, onSignOut = {},
        )
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun player() = shot("phone-player") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) {
            Controls(
                PlayerUiState(item = Fixtures.seasons[0].episodes[2], plan = Fixtures.plan, loading = false, playing = true, positionMs = 600_000, durationMs = Fixtures.plan.durationMs),
                dragMs = null, onDrag = {}, onDragEnd = {}, onTogglePlay = {}, onSeekBy = {}, onTracks = {}, onSettings = {}, onClose = {},
                onCast = {},
            )
        }
    }

    private fun castRemote(name: String, state: org.arcmediaserver.android.ui.mobile.CastUiState) = shot(name) {
        val episode = Fixtures.seasons[0].episodes[2]
        org.arcmediaserver.android.ui.mobile.CastRemote(
            state, episode.seriesTitle ?: episode.title, "S1 · E3 · ${episode.title}",
            onSeekTo = {}, onSeekBy = {}, onTogglePlay = {}, onRetry = {}, onStop = {}, onClose = {},
        )
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun castRemote() = castRemote(
        "phone-cast-remote",
        org.arcmediaserver.android.ui.mobile.CastUiState(device = "Living Room TV", positionMs = 600_000, durationMs = Fixtures.plan.durationMs, busy = false, fellBack = true),
    )

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun castRemoteProblem() = castRemote(
        "phone-cast-remote-problem",
        org.arcmediaserver.android.ui.mobile.CastUiState(
            device = "Living Room TV", positionMs = 600_000, durationMs = Fixtures.plan.durationMs, busy = false,
            problem = org.arcmediaserver.android.ui.mobile.CastProblem.LocalOnly,
        ),
    )

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun castPicker() = shot("phone-cast-picker") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().background(ArcColors.Surface).padding(top = 24.dp)) {
                org.arcmediaserver.android.ui.mobile.CastPickerBody(
                    listOf(
                        org.arcmediaserver.android.ui.mobile.CastDevice("1", "Living Room TV", "Chromecast with Google TV"),
                        org.arcmediaserver.android.ui.mobile.CastDevice("2", "Bedroom", null),
                    ),
                    onPick = {},
                )
            }
        }
    }

    private val playing = PlayerUiState(
        item = Fixtures.seasons[0].episodes[2], plan = Fixtures.plan, loading = false, playing = true,
        positionMs = 600_000, durationMs = Fixtures.plan.durationMs, subtitle = Fixtures.plan.subtitleTracks[0],
        subtitleOffsets = mapOf("1:s:3" to 500L),
    )

    /** A page of the player's sheet over the paused video, as wide as Material's sheet gets sideways. */
    private fun playerSheet(name: String, page: PlayerMenu, state: PlayerUiState = playing, back: Boolean = true, room: org.arcmediaserver.android.ui.mobile.RoomActions = org.arcmediaserver.android.ui.mobile.RoomActions()) = shot(name) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                androidx.compose.foundation.layout.Column(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = 360.dp)
                        .background(ArcColors.Surface2, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .padding(top = 22.dp),
                ) {
                    PlayerSheetPage(
                        page, state, state.plan!!,
                        info = listOf("Video" to "HEVC · 3840×1608 · 23.976 fps", "Dynamic range" to "HDR10", "Audio" to "E-AC-3 5.1"),
                        onBack = if (back) { {} } else null, onOpen = {}, onAudio = {}, onSubtitle = {}, onVersion = {}, onQuality = {},
                        onChapter = {}, onSpeed = {}, onZoom = {}, onShiftSubtitles = {}, room = room,
                    )
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerPlayback() = playerSheet("phone-player-playback", PlayerMenu.Playback, back = false)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerTracks() = playerSheet("phone-player-tracks", PlayerMenu.Subtitles, back = false)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerQuality() = playerSheet("phone-player-quality", PlayerMenu.Quality, playing.copy(automaticKbps = 4000))

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerSpeed() = playerSheet("phone-player-speed", PlayerMenu.Speed, playing.copy(speed = 1.25f))

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerChapters() = playerSheet("phone-player-chapters", PlayerMenu.Chapters, playing.copy(positionMs = 1_500_000))

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerTiming() = playerSheet("phone-player-timing", PlayerMenu.SubtitleTiming)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerInfo() = playerSheet("phone-player-info", PlayerMenu.Info)

    @Test
    fun ratingSheet() = shot("phone-rating-sheet") {
        val item = Fixtures.movieWithFile.copy(userData = Fixtures.movieWithFile.userData?.copy(rating = 8))
        Sheet { SheetBody(item) { RatingList(item, onRate = {}) } }
    }

    /** Dune with three versions: the 4K HDR file, a 1080p copy and a Director's Cut. */
    private val versions = run {
        val file = Fixtures.movieWithFile.files[0]
        val hd = file.copy(id = 12, size = 14_800_000_000, streams = listOf(file.streams[0].copy(width = 1920, height = 804, colorTransfer = "bt709", colorPrimaries = "bt709", codec = "h264")) + file.streams.drop(1))
        Fixtures.movieWithFile.copy(files = listOf(file, hd, file.copy(id = 13, edition = "Director's Cut")), userData = Fixtures.movieWithFile.userData?.copy(rating = 8))
    }

    @Test
    fun titleMenu() = shot("phone-title-menu") {
        // A title page's More, now with Play Version (it has three) and Rate (with its stars).
        Sheet {
            SheetBody(versions) {
                MenuEntries(titleMenuEntries(versions, onWatched = {}, onWatchlist = {}, onMediaInfo = {}, onQueue = {}, onPlayVersion = {}, onAddToPlaylist = {}, onRate = {}), onClose = {})
            }
        }
    }

    @Test
    fun versionSheet() = shot("phone-version-sheet") {
        Sheet { SheetBody(versions) { VersionList(versions, onPlay = {}) } }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletHome() = shot("tablet-home") {
        MobileShellFrame(MobileTab.Home, onTab = {}, profile = Fixtures.profiles[0], topBar = true, onAccount = {}) {
            MobileHomeContent(home, onCard = {}, onRetry = {}, onRetryRow = {})
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletShow() = shot("tablet-show") {
        MobileDetailsScreen(
            Details(Fixtures.show, Fixtures.seasons, next = Fixtures.seasons[0].episodes[2], initialSeason = 0),
            onPlay = { _: Item, _: Long -> }, onWatched = {}, onWatchlist = {}, onShuffle = {}, onOpen = {}, onPerson = {},
        )
    }

    // --- Watch Together ---

    private fun lobbyRoom(self: String, state: String = "paused", waitUntil: Long? = null) = org.arcmediaserver.android.data.WatchRoom(
        id = "r1", revision = 3, generation = 1, state = state, hostId = "jo", selfId = self, waitUntilMs = waitUntil,
        itemId = "m1", item = org.arcmediaserver.android.data.RoomItem("m1", "Dune: Part Two", "movie"),
        participants = listOf(
            org.arcmediaserver.android.data.WatchParticipant("jo", "Jo", ready = true, state = "paused"),
            org.arcmediaserver.android.data.WatchParticipant("sam", "Sam", ready = true, state = "paused"),
            org.arcmediaserver.android.data.WatchParticipant("alex", "Alex", ready = false, state = "waiting"),
        ),
        invited = listOf(org.arcmediaserver.android.data.InvitedName("Kim")),
    )

    private val listedRoom = org.arcmediaserver.android.data.ListedRoom(
        id = "r1", state = "paused", hostName = "Sam", hosting = false, joined = false,
        item = org.arcmediaserver.android.data.RoomItem("m1", "Dune: Part Two", "movie"),
        participants = listOf("Sam"), invited = listOf("Jo", "Kim"),
    )

    @Test
    fun homeWatchTogether() = shot("phone-home-watch-together") {
        // Rooms waiting sit under Continue Watching; the people button at the top joins with a code.
        val rooms = Fixtures.movies.take(2).mapIndexed { i, item ->
            org.arcmediaserver.android.data.cardFor(item, key = "room:r$i").copy(sub = if (i == 0) "You're hosting" else "Hosted by Sam", progress = null)
        }
        val row = org.arcmediaserver.android.ui.browse.HomeRowState(org.arcmediaserver.android.data.WatchTogetherRow, LoadState.Ready(rooms))
        MobileShellFrame(MobileTab.Home, onTab = {}, profile = Fixtures.profiles[0], topBar = true, onAccount = {}, onJoinTogether = {}, downloads = true) {
            MobileHomeContent(home.copy(rows = listOf(row) + Fixtures.homeRows, together = true), onCard = {}, onRetry = {}, onRetryRow = {})
        }
    }

    @Test
    fun togetherRoom() = shot("phone-together-room") {
        Sheet { org.arcmediaserver.android.ui.mobile.RoomBody("Dune: Part Two", listedRoom, failed = false, onJoin = {}, onDismiss = {}) }
    }

    @Test
    fun togetherJoin() = shot("phone-together-join") {
        Sheet { org.arcmediaserver.android.ui.mobile.JoinBody("ABCD-123", org.arcmediaserver.android.ui.together.JoinProblem.CodeNotFound, ready = false, onType = {}, onJoin = {}) }
    }

    @Test
    fun togetherInvite() = shot("phone-together-invite") {
        // One ticked, one who can't watch this title, a friend.
        val people = listOf(
            org.arcmediaserver.android.data.WatchPerson("p2", "Sam", color = "teal"),
            org.arcmediaserver.android.data.WatchPerson("p3", "Kids", color = "amber", canWatch = false),
            org.arcmediaserver.android.data.WatchPerson("f1", "Robin", friend = true),
        )
        Sheet {
            SheetBody(Fixtures.movies[0]) {
                org.arcmediaserver.android.ui.mobile.InviteList(Fixtures.movies[0].title, people, failed = false, chosen = setOf("p2"), busy = false, problem = null, onToggle = {}, onRetry = {}, onDone = {}, onUseCode = {})
            }
        }
    }

    @Test
    fun togetherRoomMade() = shot("phone-together-room-made") {
        Sheet { org.arcmediaserver.android.ui.mobile.RoomMadeBody("Dune: Part Two", failed = false, onJoin = {}, onClose = {}) }
    }

    private fun lobby(name: String, room: org.arcmediaserver.android.data.WatchRoom, lobby: Boolean, code: org.arcmediaserver.android.ui.together.RoomCode? = null) = shot(name) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) {
            org.arcmediaserver.android.ui.mobile.MobileTogetherOverlays(
                room = room, lobby = lobby, ended = null, code = code, serverNow = { 0L },
                onStart = {}, onLeave = {}, onNewCode = {}, onInvite = {}, onCancel = {},
            )
        }
    }

    /** A pre-roll (the video itself doesn't draw here) with the phone's Skip. */
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun preroll() = shot("phone-player-preroll") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.DarkGray)) {
            PhonePrerollSkip(onSkip = {})
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun lobbyHost() = lobby("phone-player-lobby-host", lobbyRoom("jo"), lobby = true, code = org.arcmediaserver.android.ui.together.RoomCode("r1", "ABCD1234", 0))

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun lobbyGuest() = lobby("phone-player-lobby-guest", lobbyRoom("sam"), lobby = true)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun togetherWaiting() = lobby("phone-player-waiting", lobbyRoom("sam", state = "waiting", waitUntil = 7_000), lobby = false)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun playerTogether() = playerSheet(
        "phone-player-together", PlayerMenu.Together, playing.copy(room = lobbyRoom("jo", state = "playing")), back = false,
        room = org.arcmediaserver.android.ui.mobile.RoomActions(onNewCode = {}, onInvite = {}, code = "ABCD1234"),
    )
}
