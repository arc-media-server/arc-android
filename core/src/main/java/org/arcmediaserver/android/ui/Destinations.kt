package org.arcmediaserver.android.ui

import kotlinx.serialization.Serializable
import org.arcmediaserver.android.data.Item

// Where the app can go: the TV's and the phone's navigation share these routes, so a link
// (Google TV's Continue watching, a Watch Together invitation) opens the same place in either.

@Serializable object LaunchDest
@Serializable object ServerDest
@Serializable object SignInDest
@Serializable object ProfilesDest
@Serializable object BrowseDest
/** A title's page; for an episode's card, its show's page landing on [episodeId] (as Plex). */
@Serializable data class DetailsDest(val itemId: String, val episodeId: String? = null)

/** Where a card opens: a title's own page, or for an episode, its show's page on that episode. */
fun detailsFor(item: Item) =
    if (item.isEpisode && item.parentId != null) DetailsDest(item.parentId, episodeId = item.id) else DetailsDest(item.id)
/** The player: [entryId] plays on through the queue from that entry; [carryOn] adds Auto-Play's episode to it. */
/** [together]: played in this TV's Watch Together room, which decides where and whether it plays. */
/** [preroll]: a film started from the beginning gets the pre-roll videos first (not when playing on). */
/** [download]: a download on this device (its key), played from its files. */
@Serializable data class PlayerDest(val itemId: String, val startMs: Long, val entryId: String? = null, val carryOn: Boolean = false, val fileId: Long? = null, val together: Boolean = false, val preroll: Boolean = true, val download: String? = null)

/** The phone's downloads. */
@Serializable object DownloadsDest
@Serializable data class PersonDest(val personId: Long)

/** A collection's page. */
@Serializable data class CollectionDest(val id: String)

/** A playlist's page. */
@Serializable data class PlaylistDest(val id: String)

/** A trailer or other extra, played from its file. */
@Serializable data class ExtraDest(val url: String)
