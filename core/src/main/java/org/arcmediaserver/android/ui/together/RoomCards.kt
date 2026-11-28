package org.arcmediaserver.android.ui.together

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.MediaCard
import org.arcmediaserver.android.data.WatchParticipant
import org.arcmediaserver.android.data.cardFor

private const val ROOM_KEY = "room:"

/**
 * The rooms as cards (Home's Watch Together row, and the page's): the title's artwork, "You're
 * hosting" or "Hosted by Sam" under it, and "Watching now" while the room plays, as the web's
 * WatchTogetherRow. Rooms whose title didn't load are left out.
 */
fun roomCards(rooms: List<RoomCard>, container: AppContainer): List<MediaCard> = rooms.mapNotNull { r ->
    val item = r.item ?: return@mapNotNull null
    cardFor(item, key = ROOM_KEY + r.room.id).copy(
        sub = if (r.room.hosting) container.text(R.string.together_youre_hosting) else container.text(R.string.together_hosted_by, r.room.hostName),
        tag = if (r.room.state == "playing") container.text(R.string.together_card_playing) else null,
        progress = null,
    )
}

/** The room a Watch Together card stands for. */
fun MediaCard.roomId(): String? = key.takeIf { it.startsWith(ROOM_KEY) }?.removePrefix(ROOM_KEY)

@Composable
fun statusOf(p: WatchParticipant): String = stringResource(
    when {
        !p.available -> R.string.together_status_unavailable
        p.state == "playing" -> R.string.together_status_watching
        p.ready -> R.string.together_status_ready
        else -> R.string.together_status_loading
    },
)
