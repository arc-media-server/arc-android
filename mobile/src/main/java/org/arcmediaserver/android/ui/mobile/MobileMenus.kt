package org.arcmediaserver.android.ui.mobile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.PlaylistInfo
import org.arcmediaserver.android.ui.CardActions
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.CardMenu
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.components.LocalCardMenu
import org.arcmediaserver.android.ui.details.FileInfo
import org.arcmediaserver.android.ui.details.MenuEntry
import org.arcmediaserver.android.ui.details.titleMenuEntries
import org.arcmediaserver.android.ui.details.versionLabel
import org.arcmediaserver.android.ui.details.versionsOf
import org.arcmediaserver.android.ui.theme.ArcColors

/** What the phone's card sheet shows: the title's menu, then Add to Playlist… or Media Info. */
private enum class SheetPage { Menu, Playlists, Info, Together }

/**
 * Gives every card on the phone its menu (a long press, as Plex's and Google's apps) and the title
 * page its ⋯: the TV's card menu (the same choices, in the same order, saved the same way through
 * [CardActions]) drawn as Material's bottom sheet, with a short note at the bottom of the screen.
 */
@Composable
fun MobileCardMenuHost(container: AppContainer, onOpen: ((Item) -> Unit)? = null, content: @Composable () -> Unit) {
    var notice by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val actions = remember { CardActions(container, context) { notice = it } }
    var open by remember { mutableStateOf<Item?>(null) }
    var inContinue by remember { mutableStateOf(false) }
    var queueEntry by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf(SheetPage.Menu) }
    var queueable by remember { mutableStateOf(false) }
    LaunchedEffect(open) { queueable = container.queues.supported() }
    // Watch Together, when this server and profile have it (asked once per profile). A show's room
    // is for the episode its Play would start, as on the TV.
    val together by container.together.available.collectAsState()
    LaunchedEffect(open) { container.together.check() }
    var togetherFor by remember { mutableStateOf<Item?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(3_000)
            notice = null
        }
    }
    val menu = remember(queueable, together) {
        object : CardMenu {
            override val queue: ((Item, Boolean) -> Unit)? = if (queueable) actions::queue else null
            override val watchTogether: ((Item, () -> Unit) -> Unit)? = if (!together) null else { item, _ ->
                actions.togetherTarget(item) { target ->
                    togetherFor = target
                    page = SheetPage.Together
                    open = item
                }
            }
            override fun current(item: Item) = container.withChanges(item)
            override fun offContinue(id: String) = container.offContinue[id] == true
            override fun addToPlaylist(item: Item, onClose: () -> Unit) {
                page = SheetPage.Playlists
                open = item
            }
            override fun open(item: Item, onClose: () -> Unit, anchor: androidx.compose.ui.geometry.Rect?, continueRow: Boolean, entry: String?) {
                page = SheetPage.Menu
                inContinue = continueRow
                queueEntry = entry
                open = item
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalCardMenu provides menu) { content() }
        notice?.let {
            Snackbar(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
                containerColor = ArcColors.Surface3,
                contentColor = ArcColors.Foreground,
            ) { Text(it) }
        }
    }
    val opened = open ?: return
    val item = container.withChanges(opened)
    val close = { open = null }
    CardSheet(item, onClose = close) {
        when (page) {
            SheetPage.Menu -> {
                val entries = titleMenuEntries(
                    item,
                    onWatched = { actions.toggleWatched(item) },
                    onWatchlist = { actions.toggleWatchlist(item) },
                    onMediaInfo = { page = SheetPage.Info },
                    onQueue = menu.queue?.let { q -> { next: Boolean -> q(item, next) } },
                    onRemoveContinue = if (inContinue) { -> actions.removeFromContinue(item) } else null,
                    queueMoves = actions.queueMoves(queueEntry),
                    onViewDetails = onOpen?.takeIf { inContinue }?.let { openDetails -> { openDetails(item) } },
                    onAddToPlaylist = { page = SheetPage.Playlists },
                    onWatchTogether = menu.watchTogether?.let { w -> { w(item) {} } },
                )
                MenuEntries(entries, close)
            }
            SheetPage.Playlists -> PlaylistChoices(item, actions, onDone = close)
            SheetPage.Info -> MediaInfoList(item)
            SheetPage.Together -> togetherFor?.let { target ->
                InvitePage(
                    container, org.arcmediaserver.android.ui.together.InviteTarget.NewRoom(target, target.resumeMs),
                    onUseCode = { close(); actions.startTogetherWithCode(target) },
                    onClose = close,
                )
            }
        }
    }
}

/** Material's bottom sheet, headed by the title's name and the line Arc's cards show under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardSheet(item: Item, onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ArcColors.Surface2,
    ) {
        SheetBody(item, content)
    }
}

/** A sheet's contents: drawn on its own in the screenshots, which can't capture a sheet's window. */
@Composable
internal fun SheetBody(item: Item, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
        Text(
            item.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        org.arcmediaserver.android.ui.components.cardSubtitle(org.arcmediaserver.android.data.cardFor(item))?.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 16.dp))
        }
        HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 4.dp), color = ArcColors.Surface3)
        content()
    }
}

private val sheetItemColors @Composable get() = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)

/** The title's menu, one row per choice. */
@Composable
internal fun MenuEntries(entries: List<MenuEntry>, onClose: () -> Unit) {
    Column {
        entries.forEach { e ->
            ListItem(
                headlineContent = { Text(stringResource(e.label)) },
                leadingContent = { Icon(e.icon, contentDescription = null) },
                trailingContent = e.detail?.let { d -> { Text(d, color = ArcColors.Muted) } },
                colors = sheetItemColors,
                modifier = Modifier.clickable { e.action(); if (e.closes) onClose() },
            )
        }
    }
}

/**
 * Add to Playlist…, as the TV's and the web's picker: the profile's ordinary playlists (smart ones
 * fill themselves); playlists are made on the web, so with none there's a note saying so.
 */
@Composable
private fun PlaylistChoices(item: Item, actions: CardActions, onDone: () -> Unit) {
    var loads by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<LoadState<List<PlaylistInfo>>>(LoadState.Loading) }
    LaunchedEffect(loads) {
        state = LoadState.Loading
        state = actions.playlists()
    }
    PlaylistList(item, state, onPick = { actions.addToPlaylist(item, it); onDone() }, onRetry = { loads++ })
}

@Composable
internal fun PlaylistList(item: Item, state: LoadState<List<PlaylistInfo>>, onPick: (PlaylistInfo) -> Unit, onRetry: () -> Unit) {
    val ready = (state as? LoadState.Ready)?.value?.filter { it.editable }
    Text(
        when {
            state is LoadState.Loading -> stringResource(R.string.playlist_loading)
            state is LoadState.Failed -> stringResource(R.string.playlist_load_failed)
            ready.isNullOrEmpty() -> stringResource(R.string.playlist_none_editable)
            item.isSeries -> stringResource(R.string.playlist_add_show_to, item.title)
            else -> stringResource(R.string.playlist_add_to, item.title)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = ArcColors.Muted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
    when {
        state is LoadState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        state is LoadState.Failed -> TextButton(onClick = onRetry, modifier = Modifier.padding(horizontal = 12.dp)) { Text(stringResource(R.string.action_retry)) }
        !ready.isNullOrEmpty() -> LazyColumn {
            items(ready, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(p.title) },
                    supportingContent = { Text(androidx.compose.ui.res.pluralStringResource(R.plurals.library_count, p.count, p.count), color = ArcColors.Muted) },
                    leadingContent = { Icon(ArcIcons.ListOrdered, contentDescription = null) },
                    colors = sheetItemColors,
                    modifier = Modifier.clickable { onPick(p) },
                )
            }
        }
    }
}

/** Media Info: the TV's file-by-file details (video, audio, subtitles, the file), scrolling. */
@Composable
internal fun MediaInfoList(item: Item) {
    val several = item.files.size > 1
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(item.files, key = { it.id }) { FileInfo(it, several) }
    }
}

/** The sheet's own heading for a page within it (Your Rating, Play Version). */
@Composable
private fun PageHeading(text: Int) =
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

/**
 * Rate…, as the TV's and the web's: five stars in halves, best first, the current one ticked, and
 * Clear Rating when there is one. Choosing saves it.
 */
@Composable
internal fun RatingList(item: Item, onRate: (Int) -> Unit) {
    val current = item.myRating
    PageHeading(R.string.rating_your)
    LazyColumn {
        items(org.arcmediaserver.android.data.Ratings.choices) { r ->
            ListItem(
                headlineContent = { Text(org.arcmediaserver.android.data.Ratings.stars(r)) },
                supportingContent = { Text(stringResource(R.string.rating_out_of_five, org.arcmediaserver.android.data.Ratings.outOfFive(r)), color = ArcColors.Muted) },
                trailingContent = if (r == current) { { Icon(ArcIcons.Check, contentDescription = null) } } else null,
                colors = sheetItemColors,
                modifier = Modifier.clickable { onRate(r) },
            )
        }
        if (current > 0) item {
            ListItem(
                headlineContent = { Text(stringResource(R.string.rating_clear)) },
                leadingContent = { Icon(ArcIcons.Close, contentDescription = null) },
                colors = sheetItemColors,
                modifier = Modifier.clickable { onRate(0) },
            )
        }
    }
}

/** Play Version…, as the TV's: each version by its edition (else resolution), HDR, codec and size. */
@Composable
internal fun VersionList(item: Item, onPlay: (Long) -> Unit) {
    PageHeading(R.string.details_choose_version)
    LazyColumn {
        items(versionsOf(item), key = { it.id }) { f ->
            val (name, detail) = versionLabel(f)
            ListItem(
                headlineContent = { Text(name) },
                supportingContent = detail?.let { { Text(it, color = ArcColors.Muted) } },
                leadingContent = { Icon(ArcIcons.Play, contentDescription = null) },
                colors = sheetItemColors,
                modifier = Modifier.clickable { onPlay(f.id) },
            )
        }
    }
}

private enum class TitlePage { Menu, Info, Rating, Version }

/**
 * A title page's ⋯, as the TV's: the card menu's choices with the page's own Watched, Watchlist
 * and Rate (so the page changes at once); Rate, Play Version and Media Info open in the same sheet.
 * Add to Playlist… hands over to the card menu host's list.
 */
@Composable
internal fun TitleSheet(
    item: Item,
    onWatched: () -> Unit,
    onWatchlist: () -> Unit,
    onRate: (Int) -> Unit,
    onPlayVersion: ((Long) -> Unit)?,
    onClose: () -> Unit,
) {
    val menu = LocalCardMenu.current
    var page by remember { mutableStateOf(TitlePage.Menu) }
    CardSheet(item, onClose) {
        when (page) {
            TitlePage.Info -> MediaInfoList(item)
            TitlePage.Rating -> RatingList(item) { onRate(it); onClose() }
            TitlePage.Version -> VersionList(item) { onClose(); onPlayVersion?.invoke(it) }
            TitlePage.Menu -> {
                val entries = titleMenuEntries(
                    item, onWatched, onWatchlist,
                    onMediaInfo = { page = TitlePage.Info },
                    onQueue = menu?.queue?.let { q -> { next: Boolean -> q(item, next) } },
                    onPlayVersion = if (!item.isSeries && onPlayVersion != null && versionsOf(item).size > 1) { { page = TitlePage.Version } } else null,
                    onAddToPlaylist = menu?.let { m -> { onClose(); m.addToPlaylist(item) {} } },
                    onRate = { page = TitlePage.Rating },
                    onWatchTogether = menu?.watchTogether?.let { w -> { w(item) {} } },
                )
                MenuEntries(entries, onClose)
            }
        }
    }
}
