package org.arcmediaserver.android.ui

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.PlayQueue
import org.arcmediaserver.android.data.PlaylistInfo
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.components.toUiError
import org.arcmediaserver.android.ui.details.QueueMoves

/**
 * What a card's menu does, shared by the TV's menu (a floating list) and the phone's (a bottom
 * sheet), so both save the same way: a change shows at once on every card of the title and is
 * saved to Arc; if Arc can't save it, the card goes back as it was. [notify] shows a short note
 * (what was queued, what failed); it's called on the main thread.
 */
class CardActions(
    private val container: AppContainer,
    private val context: Context,
    private val notify: (String) -> Unit,
) {
    private fun tell(text: String) {
        container.appScope.launch { withContext(Dispatchers.Main) { notify(text) } }
    }

    /** The profile's playlists, for Add to Playlist…. */
    suspend fun playlists(): LoadState<List<PlaylistInfo>> {
        val api = container.api() ?: return LoadState.Loading
        return try {
            LoadState.Ready(api.playlists())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ArcLog.Android.warn("playlists failed to load for Add to Playlist: ${e.javaClass.simpleName}")
            LoadState.Failed(e.toUiError())
        }
    }

    fun addToPlaylist(item: Item, playlist: PlaylistInfo) {
        val api = container.api() ?: return
        container.appScope.launch {
            val ok = try {
                api.addToPlaylist(playlist.id, listOf(item.id))
                true
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ArcLog.Android.warn("adding to a playlist failed: ${e.javaClass.simpleName}")
                false
            }
            tell(context.getString(if (ok) R.string.playlist_added else R.string.playlist_add_failed, item.title, playlist.title))
        }
    }

    /** Play Next ([next]) or Add to Queue. */
    fun queue(item: Item, next: Boolean) {
        container.appScope.launch {
            val done = container.queues.add(listOf(item.id), next) != null
            tell(
                context.getString(
                    when {
                        !done -> R.string.queue_failed
                        next -> R.string.queue_added_next
                        else -> R.string.queue_added
                    },
                    item.title,
                ),
            )
        }
    }

    private fun change(before: Item, after: Item, what: String, save: suspend () -> Unit) {
        container.itemChanges[before.id] = after
        container.appScope.launch {
            try {
                save()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ArcLog.Android.warn("$what from a card failed: ${e.javaClass.simpleName}")
                container.itemChanges[before.id] = before
            }
        }
    }

    fun toggleWatched(item: Item) {
        val api = container.api() ?: return
        change(item, item.withWatched(!item.watched), "marking watched") { api.setPlayed(item.id, !item.watched) }
    }

    fun toggleWatchlist(item: Item) {
        val api = container.api() ?: return
        change(item, item.withWatchlist(!item.onWatchlist), "changing the watchlist") { api.setWatchlist(item.id, !item.onWatchlist) }
    }

    /** Remove from Continue Watching: gone from the row at once, back if Arc can't save it. */
    fun removeFromContinue(item: Item) {
        val api = container.api() ?: return
        container.offContinue[item.id] = true
        container.appScope.launch {
            try {
                api.removeFromContinue(item.id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ArcLog.Android.warn("removing from Continue Watching failed: ${e.javaClass.simpleName}")
                container.offContinue.remove(item.id)
                tell(context.getString(R.string.action_remove_continue_failed))
            }
        }
    }

    private fun queueEdit(edit: suspend () -> PlayQueue?) {
        container.appScope.launch {
            if (edit() == null) tell(context.getString(R.string.queue_edit_failed))
        }
    }

    /**
     * A card on Home's Queue row: Move Earlier, Move Later and Remove from Queue, as the web
     * player's queue list (only for what's still to come).
     */
    fun queueMoves(entry: String?): QueueMoves? {
        entry ?: return null
        val q = container.queues.queue.value ?: return null
        val at = q.entries.indexOfFirst { it.id == entry }
        val current = q.currentIndex
        return QueueMoves(
            earlier = if (at > current + 1) { { queueEdit { container.queues.move(entry, -1) } } } else null,
            later = if (at > current && at < q.entries.size - 1) { { queueEdit { container.queues.move(entry, 1) } } } else null,
            remove = if (at > current) { { queueEdit { container.queues.remove(entry) } } } else null,
        )
    }

    /**
     * What a Watch Together room for [item] plays: the title itself, or for a show the episode its
     * Play would start (part-way through, else the next unwatched). Null (with a note) when a show
     * has nothing to play.
     */
    fun togetherTarget(item: Item, then: (Item) -> Unit) {
        container.appScope.launch {
            val target = if (!item.isSeries) item else runCatching {
                container.api()?.seasons(item.id)?.seasons?.filter { it.episodes.isNotEmpty() }
                    ?.let { org.arcmediaserver.android.ui.details.nextEpisode(it) }
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (target == null) notify(context.getString(R.string.together_no_episode)) else then(target)
            }
        }
    }

    /** Use a Code Instead: starts a room now (the app follows it into the lobby). */
    fun startTogetherWithCode(item: Item) {
        container.appScope.launch {
            if (!container.together.start(item, item.resumeMs)) tell(context.getString(R.string.together_start_failed))
        }
    }
}
