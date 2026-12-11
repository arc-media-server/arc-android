package org.arcmediaserver.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.ui.components.CardMenu
import org.arcmediaserver.android.ui.components.LocalCardMenu
import org.arcmediaserver.android.ui.details.MediaInfoDialog
import org.arcmediaserver.android.ui.details.MoreMenu

/**
 * Gives every card in the app its menu (hold OK, as Plex): the title page's ⋯ menu, so Watched
 * and Watchlist work from any row or grid. A change shows at once on every card of the title and
 * is saved to Arc; if Arc can't save it, the card goes back as it was.
 */
@Composable
fun CardMenuHost(container: AppContainer, onOpen: ((Item) -> Unit)? = null, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf<Pair<Item, () -> Unit>?>(null) }
    var anchor by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var info by remember { mutableStateOf(false) }
    var inContinue by remember { mutableStateOf(false) }
    var queueEntry by remember { mutableStateOf<String?>(null) }
    // Whether this server keeps a play queue (Play Next, Add to Queue), and what was just queued.
    var queueable by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    // Add to Playlist…: the title being added (and where the focus goes back), and the playlists.
    var picking by remember { mutableStateOf<Pair<Item, () -> Unit>?>(null) }
    var playlists by remember { mutableStateOf<org.arcmediaserver.android.ui.components.LoadState<List<org.arcmediaserver.android.data.PlaylistInfo>>>(org.arcmediaserver.android.ui.components.LoadState.Loading) }
    var playlistLoads by remember { mutableStateOf(0) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val actions = remember { CardActions(container, context) { notice = it } }
    androidx.compose.runtime.LaunchedEffect(picking != null, playlistLoads) {
        if (picking == null) return@LaunchedEffect
        playlists = org.arcmediaserver.android.ui.components.LoadState.Loading
        playlists = actions.playlists()
    }
    // Asked again when a menu opens (the profile may have changed); cached by the queue store.
    androidx.compose.runtime.LaunchedEffect(open) { queueable = container.queues.supported() }
    // Watch Together, when this server and profile have it (asked once per profile).
    val together by container.together.available.collectAsState()
    androidx.compose.runtime.LaunchedEffect(open) { container.together.check() }
    // Watch Together, as the web's: choose people to invite (Done makes a room waiting on their
    // Home rows), or Use a Code Instead, which starts a room now and opens the player's lobby
    // (ArcNavHost follows the room). A show's room is for the episode its Play would start
    // (part-way through, else the next unwatched).
    var inviting by remember { mutableStateOf<Pair<Item, () -> Unit>?>(null) }
    fun watchTogether(item: Item, onClose: () -> Unit) = actions.togetherTarget(item) { inviting = it to onClose }
    androidx.compose.runtime.LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(3_000)
            notice = null
        }
    }
    val menu = remember(queueable, together) {
        object : CardMenu {
            override val queue: ((Item, Boolean) -> Unit)? = if (queueable) actions::queue else null
            override val watchTogether: ((Item, () -> Unit) -> Unit)? = if (together) ::watchTogether else null
            override fun current(item: Item) = container.withChanges(item)
            override fun offContinue(id: String) = container.offContinue[id] == true
            override fun addToPlaylist(item: Item, onClose: () -> Unit) {
                picking = item to onClose
            }
            override fun open(item: Item, onClose: () -> Unit, at: androidx.compose.ui.geometry.Rect?, continueRow: Boolean, entry: String?) {
                info = false
                inContinue = continueRow
                queueEntry = entry
                anchor = at
                open = item to onClose
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalCardMenu provides menu) { content() }
        notice?.let { QueueNotice(it, Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) }
        inviting?.let { (item, restore) ->
            val done = {
                inviting = null
                restore()
            }
            org.arcmediaserver.android.ui.together.InvitePicker(
                container,
                org.arcmediaserver.android.ui.together.InviteTarget.NewRoom(item, item.resumeMs),
                onUseCode = { inviting = null; actions.startTogetherWithCode(item) },
                onClose = done,
            )
            return@Box
        }
        picking?.let { (item, restore) ->
            val done = {
                picking = null
                restore()
            }
            org.arcmediaserver.android.ui.details.PlaylistPicker(
                item, playlists,
                onPick = { p -> actions.addToPlaylist(item, p); done() },
                onRetry = { playlistLoads++ },
                onClose = done,
            )
            return@Box
        }
        val (opened, restore) = open ?: return@Box
        val item = container.withChanges(opened)
        val close = {
            open = null
            restore()
        }
        if (container.api() == null) return@Box
        if (info) {
            MediaInfoDialog(item, onClose = close)
        } else {
            MoreMenu(
                item,
                onWatched = { actions.toggleWatched(item) },
                onWatchlist = { actions.toggleWatchlist(item) },
                onMediaInfo = { info = true },
                onClose = close,
                onQueue = menu.queue?.let { q -> { next: Boolean -> q(item, next) } },
                onWatchTogether = menu.watchTogether?.let { w -> { w(item, restore) } },
                // The menu gives way to the playlist list; closing that puts the focus back on the card.
                onAddToPlaylist = {
                    open = null
                    picking = item to restore
                },
                anchor = anchor,
                queueMoves = actions.queueMoves(queueEntry),
                onViewDetails = onOpen?.takeIf { inContinue }?.let { openDetails -> { openDetails(item) } },
                // Only on Home's Continue Watching row, as the web's card menu.
                onRemoveContinue = if (!inContinue) null else { -> actions.removeFromContinue(item) },
            )
        }
    }
}

/** A short note at the bottom of the screen (what was just queued), gone after a few seconds. */
@Composable
private fun QueueNotice(text: String, modifier: Modifier = Modifier) {
    androidx.tv.material3.Text(
        text,
        style = androidx.tv.material3.MaterialTheme.typography.bodyLarge,
        color = org.arcmediaserver.android.ui.theme.ArcColors.Foreground,
        modifier = modifier
            .padding(bottom = 40.dp)
            .background(org.arcmediaserver.android.ui.theme.ArcColors.Surface3, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}
