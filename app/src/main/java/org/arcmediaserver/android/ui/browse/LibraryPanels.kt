package org.arcmediaserver.android.ui.browse

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Facet
import org.arcmediaserver.android.data.Facets
import org.arcmediaserver.android.ui.components.channelsName
import org.arcmediaserver.android.ui.components.codecName
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.requestWhenReady
import org.arcmediaserver.android.ui.components.Popover
import org.arcmediaserver.android.ui.components.PopoverItem
import org.arcmediaserver.android.ui.components.PopoverPlace
import org.arcmediaserver.android.ui.theme.ArcColors

/** The sorts a library offers, in the web's order (Rotten Tomatoes waits while rating sources are paused). */
val LibrarySorts = listOf("title", "added", "watched", "release", "year", "rating", "runtime", "shuffle")

@Composable
fun sortLabel(sort: String): String = stringResource(
    when (sort) {
        "added" -> R.string.sort_added
        "watched" -> R.string.sort_watched
        "release" -> R.string.sort_release
        "year" -> R.string.sort_year
        "rating" -> R.string.sort_rating
        "runtime" -> R.string.sort_runtime
        "shuffle" -> R.string.sort_shuffle
        else -> R.string.sort_title
    },
)

/** A sort's two directions, its usual one first (web sortDirections). */
@Composable
internal fun directions(sort: String): Pair<String, String> {
    fun s(a: Int, b: Int) = a to b
    val (a, b) = when (sort) {
        "title" -> s(R.string.direction_a_to_z, R.string.direction_z_to_a)
        "rating" -> s(R.string.direction_highest, R.string.direction_lowest)
        "runtime" -> s(R.string.direction_longest, R.string.direction_shortest)
        "watched" -> s(R.string.direction_most_recent, R.string.direction_least_recent)
        else -> s(R.string.direction_newest, R.string.direction_oldest)
    }
    return stringResource(a) to stringResource(b)
}

/** Sort by, then which way (none for Shuffle). Choosing applies it; the panel stays open. */
@Composable
fun SortPanel(query: LibraryQuery, onChoose: (LibraryQuery) -> Unit, onClose: () -> Unit, anchor: androidx.compose.ui.geometry.Rect? = null) {
    val first = remember { FocusRequester() }
    // The Apple TV app's floating list, under the Sort button (owner, 1 November).
    Popover(anchor, onClose = onClose, place = PopoverPlace.Below, width = 300.dp) {
        LazyColumn {
            item { Heading(stringResource(R.string.library_sort_by)) }
            items(LibrarySorts, key = { it }) { sort ->
                MenuItem(if (query.sort == sort) ArcIcons.Check else null, sortLabel(sort), if (query.sort == sort) Modifier.focusRequester(first) else Modifier) {
                    if (sort != query.sort) onChoose(query.copy(sort = sort, reverse = false))
                }
            }
            if (query.sort != "shuffle") {
                item {
                    val (usual, other) = directions(query.sort)
                    Spacer(Modifier.height(10.dp))
                    Heading(stringResource(R.string.library_order))
                    MenuItem(if (!query.reverse) ArcIcons.Check else null, usual) { if (query.reverse) onChoose(query.copy(reverse = false)) }
                    MenuItem(if (query.reverse) ArcIcons.Check else null, other) { if (!query.reverse) onChoose(query.copy(reverse = true)) }
                }
            }
        }
    }
    LaunchedEffect(Unit) { first.requestWhenReady() }
}

/** A library filter that has its own list of values (Unwatched only is a plain switch). */
enum class FilterKind { WatchState, Genre, Decade, Quality, Hdr, Video, Audio, Channels }

/** A filter the library offers: what it can be set to ([values], as Arc names them) and what it's set to. */
data class FilterRow(val kind: FilterKind, val values: List<String>, val chosen: String?)

/**
 * Whether to offer a video or audio filter, as the web's Filters panel: when the library has more
 * than one value (one value would filter nothing out), or one is already chosen.
 */
fun offered(values: List<Facet>, chosen: Any?): Boolean = values.size > 1 || chosen != null

/** Audio channel counts, most first (7.1 before 5.1 before Stereo), as the web lists them. */
fun channelChoices(values: List<Facet>): List<Int> = values.mapNotNull { it.value.toIntOrNull() }.distinct().sortedDescending()

/**
 * The filters a library offers, in the web's order, for the TV's panel and the phone's sheet: a
 * watch status always; a genre, decade or quality when the library has any; the video and audio
 * filters when [offered]. A value already chosen stays in its list, even when the library no longer
 * has it.
 */
fun filterRows(query: LibraryQuery, facets: Facets): List<FilterRow> = buildList {
    fun kept(values: List<String>, chosen: String?) = (values + listOfNotNull(chosen)).distinct()
    add(FilterRow(FilterKind.WatchState, listOf("played", "unstarted"), query.watchState))
    if (facets.genres.isNotEmpty()) add(FilterRow(FilterKind.Genre, facets.genres.map { it.value }, query.genre))
    if (facets.decades.isNotEmpty()) {
        add(FilterRow(FilterKind.Decade, facets.decades.mapNotNull { it.value.toIntOrNull() }.sortedDescending().map { it.toString() }, query.decade?.toString()))
    }
    if (facets.resolutions.isNotEmpty()) add(FilterRow(FilterKind.Quality, facets.resolutions.map { it.value }, query.resolution))
    if (offered(facets.dynamicRanges, query.dynamicRange)) add(FilterRow(FilterKind.Hdr, kept(facets.dynamicRanges.map { it.value }, query.dynamicRange), query.dynamicRange))
    if (offered(facets.videoCodecs, query.videoCodec)) add(FilterRow(FilterKind.Video, kept(facets.videoCodecs.map { it.value }, query.videoCodec), query.videoCodec))
    if (offered(facets.audioCodecs, query.audioCodec)) add(FilterRow(FilterKind.Audio, kept(facets.audioCodecs.map { it.value }, query.audioCodec), query.audioCodec))
    if (offered(facets.audioChannels, query.audioChannels)) {
        val chosen = query.audioChannels?.toString()
        add(FilterRow(FilterKind.Channels, kept(channelChoices(facets.audioChannels).map { it.toString() }, chosen), chosen))
    }
}

/** [this] with the filter [kind] set to [value] (null: Any). */
fun LibraryQuery.with(kind: FilterKind, value: String?): LibraryQuery = when (kind) {
    FilterKind.WatchState -> withWatchState(value)
    FilterKind.Genre -> copy(genre = value)
    FilterKind.Decade -> copy(decade = value?.toIntOrNull())
    FilterKind.Quality -> copy(resolution = value)
    FilterKind.Hdr -> copy(dynamicRange = value)
    FilterKind.Video -> copy(videoCodec = value)
    FilterKind.Audio -> copy(audioCodec = value)
    FilterKind.Channels -> copy(audioChannels = value?.toIntOrNull())
}

/** A filter's name: Watch Status, Genre, Decade… */
@Composable
fun filterName(kind: FilterKind): String = stringResource(
    when (kind) {
        FilterKind.WatchState -> R.string.filter_watch_state
        FilterKind.Genre -> R.string.filter_genre
        FilterKind.Decade -> R.string.filter_decade
        FilterKind.Quality -> R.string.filter_quality
        FilterKind.Hdr -> R.string.filter_hdr
        FilterKind.Video -> R.string.filter_video_format
        FilterKind.Audio -> R.string.filter_audio_format
        FilterKind.Channels -> R.string.filter_channels
    },
)

/** How a filter's value reads: "Watched", "1990s", "4K", "Dolby Vision", "TrueHD", "5.1"… */
@Composable
fun filterValueName(kind: FilterKind, value: String): String = when (kind) {
    FilterKind.WatchState -> watchStateName(value)
    FilterKind.Genre -> value
    FilterKind.Decade -> value.toIntOrNull()?.let { stringResource(R.string.filter_decade_value, it) } ?: value
    FilterKind.Quality -> qualityName(value)
    FilterKind.Hdr -> dynamicRangeName(value)
    FilterKind.Video, FilterKind.Audio -> codecName(value).orEmpty()
    FilterKind.Channels -> value.toIntOrNull()?.let { channelsName(it) }.orEmpty()
}

/**
 * The web's library filters that suit a remote: unwatched only, a genre, decade or quality, a
 * watch status, and the video and audio filters the library has (HDR, video format, audio format,
 * channels). Each choice applies at once; Clear Filters turns them all off.
 */
@Composable
fun FilterPanel(query: LibraryQuery, facets: Facets, onChoose: (LibraryQuery) -> Unit, onClose: () -> Unit, anchor: androidx.compose.ui.geometry.Rect? = null) {
    // The filter whose list is open; null the main list.
    var page by remember { mutableStateOf<FilterKind?>(null) }
    val first = remember(page) { FocusRequester() }
    val back = { if (page == null) onClose() else page = null }
    val any = stringResource(R.string.filter_any)
    val rows = filterRows(query, facets)
    Popover(anchor, onClose = back, place = PopoverPlace.Below, width = 320.dp) {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            val open = rows.find { it.kind == page }
            if (open == null) {
                item { Heading(stringResource(R.string.library_filters)) }
                item {
                    MenuItem(if (query.unwatched) ArcIcons.Check else null, stringResource(R.string.filter_unwatched), Modifier.focusRequester(first)) {
                        onChoose(query.withUnwatched(!query.unwatched))
                    }
                }
                items(rows, key = { it.kind.name }) { row ->
                    Choice(filterName(row.kind), row.chosen?.let { filterValueName(row.kind, it) } ?: any) { page = row.kind }
                }
                if (query.filterCount > 0) {
                    item {
                        Spacer(Modifier.height(10.dp))
                        MenuItem(ArcIcons.Close, stringResource(R.string.filter_clear)) { onChoose(query.cleared()) }
                    }
                }
            } else {
                // A page of choices: Any first, then each value; choosing goes back to the main list.
                item { Heading(filterName(open.kind)) }
                item { MenuItem(if (open.chosen == null) ArcIcons.Check else null, any, Modifier.focusRequester(first)) { onChoose(query.with(open.kind, null)); page = null } }
                items(open.values, key = { it }) { v ->
                    MenuItem(if (open.chosen == v) ArcIcons.Check else null, filterValueName(open.kind, v)) { onChoose(query.with(open.kind, v)); page = null }
                }
            }
        }
    }
    LaunchedEffect(page) { first.requestWhenReady() }
}

/** Watched or Not started (the web's watch status names). */
@Composable
internal fun watchStateName(value: String) = stringResource(if (value == "played") R.string.filter_watched else R.string.filter_not_started)

/** Dolby Vision, HDR10+, HLG, HDR10, SDR, or "Not known yet" (the web's dynamicRangeLabel). */
@Composable
fun dynamicRangeName(value: String): String = when (value) {
    "dolby_vision" -> "Dolby Vision"
    "hdr10_plus" -> "HDR10+"
    "hlg" -> "HLG"
    "hdr10" -> "HDR10"
    "sdr" -> "SDR"
    "unknown" -> stringResource(R.string.filter_hdr_unknown)
    else -> value
}

internal fun qualityName(value: String) = when (value) {
    "4k" -> "4K"
    "1080" -> "1080p"
    "720" -> "720p"
    "sd" -> "SD"
    else -> value
}

@Composable
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = ArcColors.Muted, modifier = Modifier.padding(start = 11.dp, top = 5.dp, bottom = 6.dp))

/** A choice in the list: its name on the left, a tick (or its icon) on the right. */
@Composable
private fun MenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    PopoverItem(label, icon, modifier = modifier, onClick = onClick)

/** A filter that opens its own list, showing what it's set to. */
@Composable
private fun Choice(label: String, value: String, onClick: () -> Unit) =
    MenuItem(null, "$label: $value", onClick = onClick)
