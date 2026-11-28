package org.arcmediaserver.android.ui.details

import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The title menu's choices, which the TV's floating menu and the phone's sheet both draw. */
class TitleMenuEntriesTest {
    private val film = Item(id = "m1", kind = "movie", title = "Arrival")

    @Test
    fun aFilmOffersTheQueueAndPlaylistsInTheTvOrder() {
        val labels = titleMenuEntries(film, {}, {}, {}, onQueue = {}, onAddToPlaylist = {}, onRate = {}).map { it.label }
        assertEquals(
            listOf(R.string.action_mark_watched, R.string.action_add_watchlist, R.string.queue_play_next, R.string.queue_add, R.string.playlist_add, R.string.rating_rate),
            labels,
        )
    }

    @Test
    fun choicesWithoutAnActionAreLeftOut() {
        val labels = titleMenuEntries(film, {}, {}, {}).map { it.label }
        assertEquals(listOf(R.string.action_mark_watched, R.string.action_add_watchlist), labels)
    }

    @Test
    fun aListThatOpensItsOwnPageKeepsTheMenuOpen() {
        val entries = titleMenuEntries(film, {}, {}, {}, onQueue = {}, onAddToPlaylist = {})
        assertFalse(entries.first { it.label == R.string.playlist_add }.closes)
        assertTrue(entries.first { it.label == R.string.queue_add }.closes)
    }

    @Test
    fun theQueueRowsMovesComeAfterThePlaylistChoice() {
        val entries = titleMenuEntries(film, {}, {}, {}, onAddToPlaylist = {}, queueMoves = QueueMoves(earlier = {}, remove = {}))
        assertEquals(listOf(R.string.playlist_add, R.string.queue_move_earlier, R.string.queue_remove), entries.drop(2).map { it.label })
    }

    @Test
    fun choosingRunsItsAction() {
        var queued: Boolean? = null
        titleMenuEntries(film, {}, {}, {}, onQueue = { queued = it }).first { it.label == R.string.queue_play_next }.action()
        assertEquals(true, queued)
    }
}
