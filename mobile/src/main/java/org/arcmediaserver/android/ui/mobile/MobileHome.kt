package org.arcmediaserver.android.ui.mobile

import org.arcmediaserver.android.ui.together.roomId
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.GenreMatch
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.Library
import org.arcmediaserver.android.data.MediaCard
import org.arcmediaserver.android.data.RowSource
import org.arcmediaserver.android.data.cardFor
import org.arcmediaserver.android.data.queueEntryId
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.browse.BrowseUiState
import org.arcmediaserver.android.ui.browse.BrowseViewModel
import org.arcmediaserver.android.ui.browse.Section
import org.arcmediaserver.android.ui.browse.rowTitle
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.profiles.Avatar
import org.arcmediaserver.android.ui.search.SearchGroup
import org.arcmediaserver.android.ui.search.SearchUiState
import org.arcmediaserver.android.ui.search.SearchViewModel
import org.arcmediaserver.android.ui.theme.ArcColors

/**
 * The phone's tabs, as Android's bottom navigation (a navigation rail on a tablet). The same tabs,
 * in the same order, as Arc for iPhone and iPad.
 */
enum class MobileTab { Home, Libraries, Watchlist, Downloads, Search }

/**
 * Home, Libraries, Watchlist, Downloads (when this profile may download, or has downloads here)
 * and Search under one bar, with the profile at the top right (Switch Profile,
 * Settings, Sign Out), as Google's own apps put the account. Each tab keeps its place while a
 * title's page or the player is on top, and Back from a library returns to the list.
 */
@Composable
fun MobileShell(
    onOpen: (Item) -> Unit,
    onPlay: (Item, Long, String?) -> Unit,
    onPerson: (Long) -> Unit,
    onAccount: () -> Unit,
    onOpenCollection: (String) -> Unit = {},
    onOpenPlaylist: (String) -> Unit = {},
    onPlayDownload: (org.arcmediaserver.android.downloads.LocalDownload) -> Unit = {},
) {
    val browse = arcViewModel { BrowseViewModel(it) }
    // The Downloads tab shows when this profile may download or has downloads, as on iPhone.
    val downloads = (androidx.compose.ui.platform.LocalContext.current.applicationContext as org.arcmediaserver.android.ArcApplication).container.downloads
    val access by downloads.access.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { downloads.checkAccess() }
    val hasDownloads = rememberMyDownloads().isNotEmpty()
    val search = arcViewModel { SearchViewModel(it) }
    val state by browse.state.collectAsStateWithLifecycle()
    var chosenTab by rememberSaveable { mutableStateOf(MobileTab.Home) }
    val showDownloads = access?.any == true || hasDownloads
    // Downloads going away (no longer allowed, all deleted) leaves its tab for Home.
    val tab = if (chosenTab == MobileTab.Downloads && !showDownloads) MobileTab.Home else chosenTab
    // The library open in the Libraries tab (null the list, -3 Playlists).
    var library by rememberSaveable { mutableStateOf<Long?>(null) }
    var libraryGenre by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(tab, library, libraryGenre) {
        browse.show(
            when {
                tab == MobileTab.Watchlist -> Section.Watchlist
                tab != MobileTab.Libraries -> Section.Home
                library == PLAYLISTS -> Section.Playlists
                library != null -> Section.Library(library!!, libraryGenre)
                else -> Section.Home
            },
        )
    }
    val closeLibrary: () -> Unit = {
        library = null
        if (libraryGenre != null) chosenTab = MobileTab.Search
        libraryGenre = null
    }
    BackHandler(enabled = tab == MobileTab.Libraries && library != null, onBack = closeLibrary)
    BackHandler(enabled = tab != MobileTab.Home && !(tab == MobileTab.Libraries && library != null)) { chosenTab = MobileTab.Home }
    // Watch Together: a room's card opens its choices; Home's button joins with a code.
    val container = (androidx.compose.ui.platform.LocalContext.current.applicationContext as org.arcmediaserver.android.ArcApplication).container
    var roomSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var joining by rememberSaveable { mutableStateOf(false) }
    val openCard: (MediaCard) -> Unit = { card ->
        val entry = card.queueEntryId()
        val room = card.roomId()
        when {
            room != null -> roomSheet = room
            entry != null -> onPlay(card.item, card.item.resumeMs, entry)
            else -> onOpen(card.item)
        }
    }
    roomSheet?.let { RoomSheet(container, it, onClose = { roomSheet = null }) }
    if (joining) JoinSheet(container, onClose = { joining = false })
    val profile = (state.frame as? LoadState.Ready)?.value?.profile
    MobileShellFrame(
        tab = tab,
        onTab = { t ->
            if (tab == t && t == MobileTab.Libraries) {
                library = null
                libraryGenre = null
            }
            chosenTab = t
        },
        profile = profile,
        topBar = !(tab == MobileTab.Libraries && library != null),
        onAccount = onAccount,
        downloads = showDownloads,
        onJoinTogether = if (state.together) { { joining = true } } else null,
    ) {
        when (tab) {
            MobileTab.Home -> MobileHomeContent(state, onCard = openCard, onRetry = browse::load, onRetryRow = browse::retryRow)
            MobileTab.Libraries -> when (val id = library) {
                null -> LibrariesList(state, onOpen = { library = it.id }, onPlaylists = { library = PLAYLISTS }, onRetry = browse::load)
                PLAYLISTS -> MobilePlaylists(state.playlists, onBack = closeLibrary, onOpen = { onOpenPlaylist(it.id) }, onRetry = browse::loadPlaylists)
                else -> MobileLibrary(
                    state,
                    LibraryCallbacks(
                        onBack = closeLibrary,
                        onOpen = onOpen,
                        onNeed = browse::needTitles,
                        onRetry = { browse.loadLibrary(id) },
                        onTab = browse::showLibraryTab,
                        onQuery = browse::setLibraryQuery,
                        onRetryExtras = browse::retryLibraryExtras,
                        onOpenFolder = { browse.openFolder(it) },
                        onFolderUp = browse::folderUp,
                        onOpenCollection = { onOpenCollection(it.id) },
                    ),
                )
            }
            MobileTab.Watchlist -> MobileWatchlist(state, onOpen = onOpen, onRetry = browse::loadWatchlist)
            MobileTab.Downloads -> MobileDownloadsRoute(onBack = null, onPlay = onPlayDownload)
            MobileTab.Search -> {
                val s by search.state.collectAsStateWithLifecycle()
                MobileSearch(
                    s,
                    onType = search::type,
                    onCard = { if (it.item.kind == "collection") onOpenCollection(it.item.id) else openCard(it) },
                    onPerson = onPerson,
                    onGenre = {
                        library = it.libraryId
                        libraryGenre = it.name
                        chosenTab = MobileTab.Libraries
                    },
                )
            }
        }
    }
}

/**
 * The tabs' frame: Arc's logo and the profile at the top, the tabs in a bottom navigation bar on
 * a phone or a navigation rail at the side from 600dp (a tablet, or a phone held sideways).
 */
@Composable
fun MobileShellFrame(
    tab: MobileTab,
    onTab: (MobileTab) -> Unit,
    profile: org.arcmediaserver.android.data.Profile?,
    topBar: Boolean,
    onAccount: () -> Unit,
    /** Whether the Downloads tab shows. */
    downloads: Boolean = false,
    /** Join Watch Together with a code, when this server and profile have it. */
    onJoinTogether: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val tabs = MobileTab.entries.filter { it != MobileTab.Downloads || downloads }
    // Arc's soft grey blend behind the tabs, as the Apple app's pages.
    Box(Modifier.fillMaxSize()) { org.arcmediaserver.android.ui.theme.PageWash() }
    Row(Modifier.fillMaxSize()) {
        if (wide) {
            NavigationRail(containerColor = Color.Transparent, header = { Spacer(Modifier.height(8.dp)) }) {
                tabs.forEach { t ->
                    NavigationRailItem(selected = tab == t, onClick = { onTab(t) }, icon = { Icon(t.icon(), null) }, label = { Text(t.label()) })
                }
            }
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = Color.Transparent,
            topBar = { if (topBar) ShellTopBar(profile, onAccount, onJoinTogether) },
            bottomBar = {
                if (!wide) NavigationBar(containerColor = ArcColors.Surface) {
                    tabs.forEach { t ->
                        NavigationBarItem(selected = tab == t, onClick = { onTab(t) }, icon = { Icon(t.icon(), null) }, label = { Text(t.label()) })
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) { content() }
        }
    }
}

private const val PLAYLISTS = -3L

@Composable
private fun MobileTab.label(): String = stringResource(
    when (this) {
        MobileTab.Home -> R.string.nav_home
        MobileTab.Libraries -> R.string.mobile_tab_libraries
        MobileTab.Watchlist -> R.string.row_watchlist
        MobileTab.Downloads -> R.string.downloads_title
        MobileTab.Search -> R.string.nav_search
    },
)

private fun MobileTab.icon(): ImageVector = when (this) {
    MobileTab.Home -> ArcIcons.Home
    MobileTab.Libraries -> ArcIcons.Clapperboard
    MobileTab.Watchlist -> ArcIcons.Bookmark
    MobileTab.Downloads -> ArcIcons.Download
    MobileTab.Search -> ArcIcons.Search
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShellTopBar(profile: org.arcmediaserver.android.data.Profile?, onAccount: () -> Unit, onJoinTogether: (() -> Unit)?) {
    TopAppBar(
        title = { Image(painterResource(R.drawable.arc_logo), contentDescription = stringResource(R.string.app_name), modifier = Modifier.height(24.dp).aspectRatio(136.02f / 36.2f)) },
        actions = {
            if (onJoinTogether != null) IconButton(onClick = onJoinTogether) { Icon(ArcIcons.Users, contentDescription = stringResource(R.string.together_join_title)) }
            IconButton(onClick = onAccount) {
                if (profile != null) Avatar(profile, 32.dp) else Icon(ArcIcons.Settings, contentDescription = stringResource(R.string.nav_settings))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
    )
}

/**
 * Home's rows, as the profile arranged them in Arc (the same rows as the TV): Continue Watching
 * first with wide cards, then the rest in each row's own style. Rows still loading or empty are
 * left out; Watch Together's rooms sit under Continue Watching, as on the TV.
 */
@Composable
fun MobileHomeContent(state: BrowseUiState, onCard: (MediaCard) -> Unit, onRetry: () -> Unit, onRetryRow: (org.arcmediaserver.android.data.HomeRowSpec) -> Unit) {
    when (val f = state.frame) {
        LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is LoadState.Failed -> MobileError(f.error, onRetry)
        is LoadState.Ready -> {
            // A title taken out of Continue Watching from its menu leaves the row at once, as on the TV.
            val menu = org.arcmediaserver.android.ui.components.LocalCardMenu.current
            val rows = state.rows.map { r ->
                val cards = r.cards
                if (menu != null && r.spec.source is RowSource.Continue && cards is LoadState.Ready) r.copy(cards = LoadState.Ready(cards.value.filterNot { menu.offContinue(it.item.id) })) else r
            }
            val shown = org.arcmediaserver.android.data.placeRoomsRow(
                rows.filter { (it.cards as? LoadState.Ready)?.value?.isNotEmpty() == true || it.cards is LoadState.Failed },
                isRooms = { it.spec.source == RowSource.WatchTogether },
                isContinue = { it.spec.source is RowSource.Continue },
            )
            if (shown.isEmpty() && rows.none { it.cards is LoadState.Loading }) {
                Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.home_empty_body), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, textAlign = TextAlign.Center)
                }
                return
            }
            LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxSize()) {
                items(shown, key = { it.spec.id }) { row ->
                    when (val c = row.cards) {
                        is LoadState.Ready -> androidx.compose.runtime.CompositionLocalProvider(
                            org.arcmediaserver.android.ui.components.LocalInContinueRow provides (row.spec.source is RowSource.Continue),
                        ) {
                            MobileShelf(rowTitle(row.spec), c.value, landscape = row.spec.style != org.arcmediaserver.android.data.CardStyle.Poster, onClick = onCard)
                        }
                        is LoadState.Failed -> Column(Modifier.padding(horizontal = pageMargin())) {
                            Text(rowTitle(row.spec), style = MaterialTheme.typography.titleMedium)
                            androidx.compose.material3.TextButton(onClick = { onRetryRow(row.spec) }) { Text(stringResource(R.string.action_retry)) }
                        }
                        LoadState.Loading -> Unit
                    }
                }
            }
        }
    }
}

/** The profile's libraries in Arc's order, then Playlists. (The Watchlist has its own tab.) */
@Composable
internal fun LibrariesList(state: BrowseUiState, onOpen: (Library) -> Unit, onPlaylists: () -> Unit, onRetry: () -> Unit) {
    when (val f = state.frame) {
        LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is LoadState.Failed -> MobileError(f.error, onRetry)
        is LoadState.Ready -> LazyColumn(Modifier.fillMaxSize()) {
            items(f.value.libraries, key = { it.id }) { lib ->
                ListItem(
                    headlineContent = { Text(lib.name) },
                    leadingContent = { Icon(libraryIcon(lib), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = ArcColors.Background),
                    modifier = Modifier.clickable { onOpen(lib) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.nav_playlists)) },
                    leadingContent = { Icon(ArcIcons.ListOrdered, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = ArcColors.Background),
                    modifier = Modifier.clickable(onClick = onPlaylists),
                )
            }
        }
    }
}

private fun libraryIcon(lib: Library): ImageVector = when (lib.kind) {
    "movies" -> ArcIcons.Film
    "shows" -> ArcIcons.Tv
    else -> ArcIcons.Folder
}

/** The Watchlist tab: the profile's Watchlist, newest first, as a poster grid. */
@Composable
internal fun MobileWatchlist(state: BrowseUiState, onOpen: (Item) -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        when (val w = state.watchlist) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is LoadState.Failed -> MobileError(w.error, onRetry)
            is LoadState.Ready -> if (w.value.isEmpty()) {
                Text(stringResource(R.string.watchlist_empty), style = MaterialTheme.typography.bodyLarge, color = ArcColors.Muted, modifier = Modifier.padding(pageMargin()))
            } else {
                val margin = pageMargin()
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    contentPadding = PaddingValues(start = margin, end = margin, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(w.value.size, key = { w.value[it].id }) { i ->
                        val item = w.value[i]
                        MobileCard(cardFor(item), landscape = false, onClick = { onOpen(item) }, width = androidx.compose.ui.unit.Dp.Unspecified, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** Search across libraries as you type. */
@Composable
fun MobileSearch(
    state: SearchUiState,
    onType: (String) -> Unit,
    onCard: (MediaCard) -> Unit,
    onPerson: (Long) -> Unit,
    onGenre: (GenreMatch) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.text,
            onValueChange = onType,
            singleLine = true,
            leadingIcon = { Icon(ArcIcons.Search, contentDescription = null) },
            trailingIcon = if (state.text.isNotEmpty()) { { IconButton(onClick = { onType("") }) { Icon(ArcIcons.Close, contentDescription = stringResource(R.string.mobile_clear_search)) } } } else null,
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 8.dp),
        )
        when {
            state.text.isBlank() -> Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(pageMargin()))
            state.error != null -> Text(stringResource(R.string.search_failed), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Error, modifier = Modifier.padding(pageMargin()))
            state.sections.isEmpty() && state.searching -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.sections.isEmpty() && state.query.isNotEmpty() -> Text(stringResource(R.string.search_empty, state.query), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(pageMargin()))
            else -> LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                items(state.sections, key = { it.group.name }) { section ->
                    val title = stringResource(section.group.label)
                    when (section.group) {
                        SearchGroup.People -> PeopleRow(
                            title,
                            section.people.map { Triple(it.name, it.image, null) },
                            onClick = { i -> onPerson(section.people[i].id) },
                        )
                        SearchGroup.Genres -> GenreResults(title, section.genres, onGenre)
                        else -> MobileShelf(title, section.cards, landscape = section.group == SearchGroup.Episodes, onClick = onCard)
                    }
                }
            }
        }
    }
}


@Composable
private fun GenreResults(title: String, genres: List<GenreMatch>, onGenre: (GenreMatch) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = pageMargin()))
        LazyRow(
            contentPadding = PaddingValues(horizontal = pageMargin()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(genres, key = { "${it.libraryId}:${it.name}" }) { genre ->
                AssistChip(
                    onClick = { onGenre(genre) },
                    label = {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(genre.name)
                            if (genre.libraryName.isNotBlank()) {
                                Text(genre.libraryName, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    },
                )
            }
        }
    }
}
