package org.arcmediaserver.android.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Facet
import org.arcmediaserver.android.data.Facets
import org.arcmediaserver.android.ui.components.channelsName
import org.arcmediaserver.android.ui.components.codecName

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
fun directions(sort: String): Pair<String, String> {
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

/** Watched or Not started (the web's watch status names). */
@Composable
fun watchStateName(value: String) = stringResource(if (value == "played") R.string.filter_watched else R.string.filter_not_started)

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

fun qualityName(value: String) = when (value) {
    "4k" -> "4K"
    "1080" -> "1080p"
    "720" -> "720p"
    "sd" -> "SD"
    else -> value
}
