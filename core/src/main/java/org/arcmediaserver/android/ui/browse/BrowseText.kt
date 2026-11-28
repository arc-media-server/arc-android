package org.arcmediaserver.android.ui.browse

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.HomeRowSpec
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.Library
import org.arcmediaserver.android.data.PlaylistInfo
import org.arcmediaserver.android.data.RowSource
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.LocalImageUrl
import org.arcmediaserver.android.ui.components.text

fun libraryIcon(lib: Library): ImageVector = when (lib.kind) {
    "shows" -> ArcIcons.Tv
    "videos" -> ArcIcons.Clapperboard
    else -> ArcIcons.Film
}

@Composable
fun rowTitle(spec: HomeRowSpec): String = when (val s = spec.source) {
    is RowSource.Continue -> stringResource(R.string.row_continue)
    RowSource.NextUp -> stringResource(R.string.row_next_up)
    RowSource.Watchlist -> stringResource(R.string.row_watchlist)
    is RowSource.Recent -> stringResource(R.string.row_recent, s.library.name)
    is RowSource.Custom -> s.title
    is RowSource.Seasonal -> stringResource(
        when (s.pick) {
            org.arcmediaserver.android.data.SeasonalPick.Romance -> R.string.row_seasonal_romance
            org.arcmediaserver.android.data.SeasonalPick.Horror -> R.string.row_seasonal_horror
            org.arcmediaserver.android.data.SeasonalPick.Christmas -> R.string.row_seasonal_christmas
        },
    )
    is RowSource.Collection -> s.title.ifBlank { stringResource(R.string.row_collection) }
    is RowSource.Playlist -> s.title.ifBlank { stringResource(R.string.row_playlist) }
    RowSource.Queue -> stringResource(R.string.row_queue)
    RowSource.WatchTogether -> stringResource(R.string.together_row_title)
}

/** A title's clear logo, or its name in large type when it has none (or it doesn't load). */
@Composable
fun TitleLogo(item: Item, maxHeight: Dp = 96.dp, maxWidth: Dp = 420.dp, textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.displaySmall) {
    val title = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val logo = logoOf(item)
    var failed by remember(logo) { mutableStateOf(false) }
    if (logo != null && !failed) {
        AsyncImage(
            model = LocalImageUrl.current(logo),
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomStart,
            onError = { failed = true },
            modifier = Modifier.height(maxHeight).widthIn(max = maxWidth),
        )
    } else {
        Text(title, style = textStyle, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = maxWidth + 80.dp))
    }
}

@Composable
fun runtimeText(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.hours_minutes, minutes / 60, minutes % 60) else stringResource(R.string.minutes, minutes)

/** A Recommended row's title in the app's language, from what the server says it is (web recommendedTitle). */
@Composable
fun recommendedTitle(row: org.arcmediaserver.android.data.RecommendedRow, library: Library): String {
    val shows = library.kind == "shows"
    val name = row.name.orEmpty()
    return when (row.type) {
        "continue" -> stringResource(R.string.rec_continue)
        "recently_released" -> stringResource(R.string.rec_recently_released)
        "recently_added" -> stringResource(R.string.rec_recently_added, row.name ?: library.name)
        "start_watching" -> stringResource(R.string.rec_start_watching)
        "because_you_watched" -> stringResource(R.string.rec_because_you_watched, name)
        "top_rated" -> stringResource(if (shows) R.string.rec_top_rated_shows else R.string.rec_top_rated_movies)
        "recently_watched" -> stringResource(if (shows) R.string.rec_recently_watched_episodes else R.string.rec_recently_watched)
        "rediscover" -> stringResource(R.string.rec_rediscover)
        "more_in_genre" -> stringResource(R.string.rec_more_in_genre, name)
        "top_in_genre" -> stringResource(if (shows) R.string.rec_top_shows_in_genre else R.string.rec_top_movies_in_genre, name)
        "top_by_person" -> stringResource(
            when {
                row.role == "director" && shows -> R.string.rec_top_shows_by
                row.role == "director" -> R.string.rec_top_movies_by
                shows -> R.string.rec_top_shows_with
                else -> R.string.rec_top_movies_with
            },
            name,
        )
        "top_unwatched" -> stringResource(R.string.rec_top_unwatched)
        else -> row.title
    }
}

// Playlists, as the web's and Plex's: the profile's playlists (made on the web) from the sidebar,
// each a mosaic of its posters, and a playlist's page with Play, Shuffle and its titles in order.

/** A playlist's count and length: "6 titles · 12 hr 49 min". */
@Composable
fun playlistLine(p: PlaylistInfo, n: Int): String {
    val minutes = (p.durationMs / 60000).toInt()
    return listOfNotNull(pluralStringResource(R.plurals.library_count, n, n), if (minutes > 0) runtimeText(minutes) else null).joinToString(" · ")
}

/** Whose palette matches [backdropOf]: the show's for an episode shown with its show's backdrop. */
fun paletteIdOf(item: Item): String = if (item.isEpisode && item.images?.seriesBackdrop != null && item.parentId != null) item.parentId else item.id

/** The backdrop for a title: its own, or its show's for an episode. */
fun backdropOf(item: Item): String? = item.images?.let { if (item.isEpisode) it.seriesBackdrop ?: it.backdropFull ?: it.backdrop else it.backdropFull ?: it.backdrop }

/** The clear logo for a title: its own, or its show's for an episode. */
fun logoOf(item: Item): String? = item.images?.let { if (item.isEpisode) it.seriesLogo ?: it.logo else it.logo }
