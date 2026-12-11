package org.arcmediaserver.android.ui.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.CollectionRef
import org.arcmediaserver.android.data.Facets
import org.arcmediaserver.android.data.FolderPage
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.Library
import org.arcmediaserver.android.data.MediaCard
import org.arcmediaserver.android.data.PlaylistInfo
import org.arcmediaserver.android.data.RecommendedRow
import org.arcmediaserver.android.data.cardFor
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.browse.BrowseUiState
import org.arcmediaserver.android.ui.browse.CollectionViewModel
import org.arcmediaserver.android.ui.browse.FilterKind
import org.arcmediaserver.android.ui.browse.LibraryPage
import org.arcmediaserver.android.ui.browse.LibraryQuery
import org.arcmediaserver.android.ui.browse.LibrarySorts
import org.arcmediaserver.android.ui.browse.LibraryTab
import org.arcmediaserver.android.ui.browse.PlaylistViewModel
import org.arcmediaserver.android.ui.browse.directions
import org.arcmediaserver.android.ui.browse.filterName
import org.arcmediaserver.android.ui.browse.filterRows
import org.arcmediaserver.android.ui.browse.filterValueName
import org.arcmediaserver.android.ui.browse.libraryTabs
import org.arcmediaserver.android.ui.browse.playlistLine
import org.arcmediaserver.android.ui.browse.recommendedTitle
import org.arcmediaserver.android.ui.browse.sortLabel
import org.arcmediaserver.android.ui.browse.with
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.theme.ArcColors

/** What a library page does, from the Libraries tab (the shared BrowseViewModel). */
class LibraryCallbacks(
    val onBack: () -> Unit,
    val onOpen: (Item) -> Unit,
    val onNeed: (Int) -> Unit,
    val onRetry: () -> Unit,
    val onTab: (LibraryTab) -> Unit,
    val onQuery: (LibraryQuery) -> Unit,
    val onRetryExtras: () -> Unit,
    val onOpenFolder: (String) -> Unit,
    val onFolderUp: () -> Unit,
    val onOpenCollection: (CollectionRef) -> Unit,
    val onContinue: (Item) -> Unit = onOpen,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(ArcIcons.ArrowLeft, contentDescription = stringResource(R.string.mobile_back)) } },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        windowInsets = WindowInsets(0),
    )
}

/** Recommended, Library, Folders, Collections: the TV's and Plex's names for a library's tabs. */
@Composable
private fun tabLabel(tab: LibraryTab) = stringResource(
    when (tab) {
        LibraryTab.Recommended -> R.string.library_tab_recommended
        LibraryTab.Titles -> R.string.library_tab_library
        LibraryTab.Folders -> R.string.library_tab_folders
        LibraryTab.Collections -> R.string.library_tab_collections
    },
)

private enum class LibrarySheet { Sort, Filters }

/**
 * A library, as the TV's (and Plex's phone app): its name, then Material's tabs (Recommended, its
 * titles, Folders for home videos, Collections when it has any). The titles have Sort and Filters
 * chips above the grid, each opening a bottom sheet with the TV's choices; Back in a folder goes up.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileLibrary(state: BrowseUiState, on: LibraryCallbacks) {
    var sheet by rememberSaveable { mutableStateOf<LibrarySheet?>(null) }
    Column(Modifier.fillMaxSize()) {
        val page = (state.library as? LoadState.Ready)?.value
        PageTopBar(page?.library?.name.orEmpty(), on.onBack)
        when (val l = state.library) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is LoadState.Failed -> MobileError(l.error, on.onRetry)
            is LoadState.Ready -> {
                val lib = l.value.library
                val extras = state.libraryExtras
                val tabs = libraryTabs(lib, extras)
                val tab = state.libraryTab.takeIf { it in tabs } ?: LibraryTab.Titles
                if (tabs.size > 1) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex = tabs.indexOf(tab),
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = ArcColors.Foreground,
                        edgePadding = pageMargin() - 16.dp,
                        divider = { HorizontalDivider(color = ArcColors.Surface3) },
                    ) {
                        tabs.forEach { t ->
                            Tab(
                                selected = t == tab,
                                onClick = { on.onTab(t) },
                                text = { Text(tabLabel(t)) },
                                unselectedContentColor = ArcColors.Muted,
                            )
                        }
                    }
                }
                when (tab) {
                    LibraryTab.Recommended -> Extra(extras.recommended, on.onRetryExtras) { rows -> RecommendedList(rows, lib, on.onOpen, on.onContinue) }
                    LibraryTab.Titles -> Column {
                        LibraryChips(l.value.query, extras.facets, onSort = { sheet = LibrarySheet.Sort }, onFilters = { sheet = LibrarySheet.Filters })
                        LibraryGrid(l.value, on.onOpen, on.onNeed)
                    }
                    LibraryTab.Folders -> {
                        BackHandler(enabled = extras.folderPath.isNotEmpty(), onBack = on.onFolderUp)
                        Extra(extras.folders, on.onRetryExtras) { folders -> FolderGrid(lib, folders, on.onOpenFolder, on.onOpen) }
                    }
                    LibraryTab.Collections -> Extra(extras.collections, on.onRetryExtras) { c -> CollectionGrid(c, on.onOpenCollection) }
                }
                val query = l.value.query
                when (sheet) {
                    LibrarySheet.Sort -> Sheet(onClose = { sheet = null }) { SortChoices(query, on.onQuery) }
                    LibrarySheet.Filters -> Sheet(onClose = { sheet = null }) { FilterChoices(query, extras.facets, on.onQuery) }
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun <T> Extra(state: LoadState<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is LoadState.Failed -> MobileError(state.error, onRetry)
        is LoadState.Ready -> content(state.value)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ArcColors.Surface2) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) { content() }
    }
}

private val chipColors @Composable get() = FilterChipDefaults.filterChipColors(
    containerColor = Color.Transparent,
    labelColor = ArcColors.Foreground,
    iconColor = ArcColors.Foreground,
    selectedContainerColor = ArcColors.Foreground,
    selectedLabelColor = ArcColors.Background,
    selectedLeadingIconColor = ArcColors.Background,
    selectedTrailingIconColor = ArcColors.Background,
)

/** The sort it's in ("Title") and Filters (white when any is on, with how many). */
@Composable
internal fun LibraryChips(query: LibraryQuery, facets: Facets, onSort: () -> Unit, onFilters: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = pageMargin(), vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = false,
            onClick = onSort,
            label = { Text(sortLabel(query.sort)) },
            leadingIcon = { Icon(ArcIcons.ArrowUpDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
            colors = chipColors,
        )
        val n = query.filterCount
        FilterChip(
            selected = n > 0,
            onClick = onFilters,
            label = { Text(if (n > 0) pluralStringResource(R.plurals.library_filters_on, n, n) else stringResource(R.string.library_filters)) },
            leadingIcon = { Icon(ArcIcons.Sliders, contentDescription = null, modifier = Modifier.size(18.dp)) },
            colors = chipColors,
        )
    }
}

@Composable
private fun SheetHeading(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = ArcColors.Muted, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))

private val rowColors @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** A choice with a tick when it's the one in use. */
@Composable
private fun Pick(label: String, chosen: Boolean, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(label) },
    trailingContent = if (chosen) { { Icon(ArcIcons.Check, contentDescription = null) } } else null,
    colors = rowColors,
    modifier = Modifier.clickable(onClick = onClick),
)

/** The TV's sort list: Sort by, then which way (none for Shuffle). Choosing applies it at once. */
@Composable
internal fun SortChoices(query: LibraryQuery, onChoose: (LibraryQuery) -> Unit) {
    LazyColumn {
        item { SheetHeading(stringResource(R.string.library_sort_by)) }
        items(LibrarySorts, key = { it }) { sort ->
            Pick(sortLabel(sort), query.sort == sort) { if (sort != query.sort) onChoose(query.copy(sort = sort, reverse = false)) }
        }
        if (query.sort != "shuffle") {
            item {
                val (usual, other) = directions(query.sort)
                SheetHeading(stringResource(R.string.library_order))
                Pick(usual, !query.reverse) { if (query.reverse) onChoose(query.copy(reverse = false)) }
                Pick(other, query.reverse) { if (!query.reverse) onChoose(query.copy(reverse = true)) }
            }
        }
    }
}

/**
 * The TV's filters (the same rules, from [filterRows]): Unwatched only as a switch, then each
 * filter the library offers with what it's set to; tapping one lists its values, Any first.
 */
@Composable
internal fun FilterChoices(query: LibraryQuery, facets: Facets, onChoose: (LibraryQuery) -> Unit, startOn: FilterKind? = null) {
    var open by remember { mutableStateOf(startOn) }
    val any = stringResource(R.string.filter_any)
    val rows = filterRows(query, facets)
    val row = rows.find { it.kind == open }
    BackHandler(enabled = row != null) { open = null }
    LazyColumn {
        if (row == null) {
            item { SheetHeading(stringResource(R.string.library_filters)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.filter_unwatched)) },
                    trailingContent = {
                        Switch(
                            checked = query.unwatched,
                            onCheckedChange = { onChoose(query.withUnwatched(it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ArcColors.Background, checkedTrackColor = ArcColors.Foreground),
                        )
                    },
                    colors = rowColors,
                    modifier = Modifier.clickable { onChoose(query.withUnwatched(!query.unwatched)) },
                )
            }
            items(rows, key = { it.kind.name }) { r ->
                ListItem(
                    headlineContent = { Text(filterName(r.kind)) },
                    supportingContent = { Text(r.chosen?.let { filterValueName(r.kind, it) } ?: any, color = ArcColors.Muted) },
                    trailingContent = { Icon(ArcIcons.ChevronRight, contentDescription = null) },
                    colors = rowColors,
                    modifier = Modifier.clickable { open = r.kind },
                )
            }
            if (query.filterCount > 0) {
                item {
                    OutlinedButton(onClick = { onChoose(query.cleared()) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.filter_clear))
                    }
                }
            }
        } else {
            item {
                ListItem(
                    headlineContent = { Text(filterName(row.kind), style = MaterialTheme.typography.titleSmall) },
                    leadingContent = { Icon(ArcIcons.ArrowLeft, contentDescription = stringResource(R.string.mobile_back)) },
                    colors = rowColors,
                    modifier = Modifier.clickable { open = null },
                )
            }
            item { Pick(any, row.chosen == null) { onChoose(query.with(row.kind, null)); open = null } }
            items(row.values, key = { it }) { v ->
                Pick(filterValueName(row.kind, v), row.chosen == v) { onChoose(query.with(row.kind, v)); open = null }
            }
        }
    }
}

/** A grid that fills the width: posters, or wide cards for home videos and their folders. */
@Composable
private fun CardsGrid(landscape: Boolean, content: LazyGridScope.() -> Unit) {
    val margin = pageMargin()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (landscape) 160.dp else 104.dp),
        contentPadding = PaddingValues(start = margin, end = margin, top = 4.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
        content = content,
    )
}

@Composable
private fun GridCard(card: MediaCard, landscape: Boolean, onClick: () -> Unit) =
    MobileCard(card, landscape, onClick = onClick, width = androidx.compose.ui.unit.Dp.Unspecified, modifier = Modifier.fillMaxWidth())

@Composable
private fun Empty(text: String) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = ArcColors.Muted, modifier = Modifier.padding(pageMargin()))

/**
 * A library's titles, loaded a page at a time as the grid scrolls, in the sort and filters chosen;
 * with filters on and nothing left, the TV's "Nothing matches".
 */
@Composable
internal fun LibraryGrid(page: LibraryPage, onOpen: (Item) -> Unit, onNeed: (Int) -> Unit) {
    if (page.total == 0) {
        Empty(stringResource(if (page.query.filterCount > 0) R.string.library_nothing_matches else R.string.library_empty))
        return
    }
    val landscape = page.library.kind == "videos"
    CardsGrid(landscape) {
        items(page.total, key = { it }) { i ->
            val item = page.items[i]
            if (item == null) {
                androidx.compose.runtime.LaunchedEffect(i) { onNeed(i) }
                Box(Modifier.fillMaxWidth().aspectRatio(if (landscape) 16f / 9f else 2f / 3f).background(ArcColors.Surface, RoundedCornerShape(8.dp)))
            } else {
                GridCard(cardFor(item), landscape) { onOpen(item) }
            }
        }
    }
}

/**
 * Recommended, as the TV's: the server's rows in its order, each titled from its type; rows
 * carrying on and episodes are wide unless the server owner chose a style.
 */
@Composable
internal fun RecommendedList(rows: List<RecommendedRow>, library: Library, onOpen: (Item) -> Unit, onContinue: (Item) -> Unit) {
    if (rows.isEmpty()) {
        Empty(stringResource(R.string.library_recommended_empty))
        return
    }
    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxSize()) {
        itemsIndexed(rows, key = { i, r -> "$i:${r.type}:${r.name}:${r.genre}" }) { _, row ->
            val episodes = row.items.any { it.isEpisode }
            val style = row.style.ifEmpty { if (row.type == "continue" || episodes) "thumb" else "poster" }
            androidx.compose.runtime.CompositionLocalProvider(
                org.arcmediaserver.android.ui.components.LocalInContinueRow provides (row.type == "continue"),
            ) {
                MobileShelf(recommendedTitle(row, library), row.items.map { cardFor(it) }, landscape = style != "poster", onClick = {
                    if (row.type == "continue") onContinue(it.item) else onOpen(it.item)
                })
            }
        }
    }
}

/** A library's collections, as posters (wide for home videos' folder collections). */
@Composable
internal fun CollectionGrid(collections: List<CollectionRef>, onOpen: (CollectionRef) -> Unit) {
    val landscape = collections.isNotEmpty() && collections.all { it.kind == "folder" }
    CardsGrid(landscape) {
        items(collections.size, key = { collections[it].id }) { i ->
            val c = collections[i]
            val card = MediaCard(
                key = c.id, item = Item(id = c.id, kind = "collection", title = c.title, images = c.images),
                poster = c.images?.primary, thumb = c.images?.backdrop ?: c.images?.primary, progress = null,
                sub = pluralStringResource(R.plurals.library_count, c.count, c.count),
            )
            GridCard(card, landscape) { onOpen(c) }
        }
    }
}

/**
 * A home videos library folder by folder, as the TV's: the way down above, the folders (a video's
 * picture and how many videos), then the folder's own videos.
 */
@Composable
internal fun FolderGrid(library: Library, page: FolderPage, onOpenFolder: (String) -> Unit, onOpen: (Item) -> Unit) {
    val count = page.folders.size + page.items.size
    val tag = stringResource(R.string.folder_tag)
    CardsGrid(landscape = true) {
        if (page.trail.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    (listOf(library.name) + page.trail.map { it.name }).joinToString("  ›  "),
                    style = MaterialTheme.typography.titleSmall, color = ArcColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count == 0) item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.library_empty), color = ArcColors.Muted) }
        items(page.folders.size, key = { "f:" + page.folders[it].path }) { i ->
            val f = page.folders[i]
            val card = MediaCard(
                key = "f:" + f.path, item = Item(id = "", kind = "folder", title = f.name), poster = null, thumb = f.cover, progress = null,
                sub = pluralStringResource(R.plurals.folder_videos, f.count, f.count), tag = tag,
            )
            GridCard(card, landscape = true) { onOpenFolder(f.path) }
        }
        items(page.items.size, key = { "v:" + page.items[it].id }) { i ->
            val item = page.items[i]
            GridCard(cardFor(item), landscape = true) { onOpen(item) }
        }
    }
}

/** The profile's playlists (made on the web), each a mosaic of its posters, as the TV's. */
@Composable
internal fun MobilePlaylists(state: LoadState<List<PlaylistInfo>>, onBack: () -> Unit, onOpen: (PlaylistInfo) -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageTopBar(stringResource(R.string.nav_playlists), onBack)
        Extra(state, onRetry) { list ->
            if (list.isEmpty()) {
                Empty(stringResource(R.string.playlists_empty))
            } else {
                CardsGrid(landscape = false) {
                    items(list.size, key = { list[it].id }) { i ->
                        val p = list[i]
                        val card = MediaCard(
                            key = p.id, item = Item(id = p.id, kind = "playlist", title = p.title),
                            poster = p.images.firstOrNull(), thumb = null, progress = null, mosaic = p.images,
                            sub = pluralStringResource(R.plurals.library_count, p.count, p.count),
                        )
                        GridCard(card, landscape = false) { onOpen(p) }
                    }
                }
            }
        }
    }
}

/**
 * A page of titles (a collection's or a playlist's), as the TV's: its name in the top bar, a line
 * (how many, how long), the description, Play and Shuffle when it plays through a queue, then the grid.
 */
@Composable
internal fun MobileTitlesPage(
    title: String,
    line: String,
    overview: String?,
    items: List<Item>,
    landscape: Boolean,
    empty: String?,
    onBack: () -> Unit,
    onOpen: (Item) -> Unit,
    onPlay: ((shuffle: Boolean) -> Unit)?,
) {
    Column(Modifier.fillMaxSize()) {
        PageTopBar(title, onBack)
        CardsGrid(landscape) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted)
                    if (!overview.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(overview, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    if (onPlay != null && items.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onPlay(false) },
                                colors = ButtonDefaults.buttonColors(containerColor = ArcColors.Foreground, contentColor = ArcColors.Background),
                            ) {
                                Icon(ArcIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_play))
                            }
                            OutlinedButton(onClick = { onPlay(true) }) {
                                Icon(ArcIcons.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_shuffle))
                            }
                        }
                    }
                    if (items.isEmpty() && empty != null) {
                        Spacer(Modifier.height(16.dp))
                        Text(empty, color = ArcColors.Muted)
                    }
                }
            }
            items(items.size, key = { "${items[it].id}:$it" }) { i ->
                val item = items[i]
                GridCard(cardFor(item), landscape) { onOpen(item) }
            }
        }
    }
}

/** A collection's page, from the shared CollectionViewModel. */
@Composable
fun MobileCollectionRoute(id: String, onBack: () -> Unit, onOpen: (Item) -> Unit, onPlayQueued: (Item, String) -> Unit) {
    val vm = arcViewModel { CollectionViewModel(it, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val canQueue by vm.canQueue.collectAsStateWithLifecycle()
    when (val s = state) {
        LoadState.Loading -> Column { PageTopBar("", onBack); Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        is LoadState.Failed -> Column { PageTopBar("", onBack); MobileError(s.error, vm::load) }
        is LoadState.Ready -> MobileTitlesPage(
            title = s.value.collection.title,
            line = pluralStringResource(R.plurals.library_count, s.value.items.size, s.value.items.size),
            overview = s.value.collection.overview,
            items = s.value.items,
            landscape = s.value.collection.kind == "folder",
            empty = null,
            onBack = onBack,
            onOpen = onOpen,
            onPlay = if (canQueue) { shuffle -> vm.play(shuffle, onPlayQueued) } else null,
        )
    }
}

/** A playlist's page, from the shared PlaylistViewModel: its titles in the playlist's order. */
@Composable
fun MobilePlaylistRoute(id: String, onBack: () -> Unit, onOpen: (Item) -> Unit, onPlayQueued: (Item, String) -> Unit) {
    val vm = arcViewModel { PlaylistViewModel(it, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val canQueue by vm.canQueue.collectAsStateWithLifecycle()
    when (val s = state) {
        LoadState.Loading -> Column { PageTopBar("", onBack); Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        is LoadState.Failed -> Column { PageTopBar("", onBack); MobileError(s.error, vm::load) }
        is LoadState.Ready -> {
            val items = s.value.entries.map { it.item }
            MobileTitlesPage(
                title = s.value.playlist.title,
                line = playlistLine(s.value.playlist, items.size),
                overview = null,
                items = items,
                landscape = false,
                empty = stringResource(R.string.playlist_empty),
                onBack = onBack,
                onOpen = onOpen,
                onPlay = if (canQueue) { shuffle -> vm.play(shuffle, onPlayQueued) } else null,
            )
        }
    }
}

