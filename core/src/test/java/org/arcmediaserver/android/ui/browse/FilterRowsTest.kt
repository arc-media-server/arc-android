package org.arcmediaserver.android.ui.browse

import org.arcmediaserver.android.data.Facet
import org.arcmediaserver.android.data.Facets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which filters a library offers, for the TV's panel and the phone's sheet alike. */
class FilterRowsTest {
    private fun f(vararg v: String) = v.map { Facet(it, 3) }

    @Test
    fun aPlainLibraryOffersOnlyTheWatchStatus() {
        assertEquals(listOf(FilterKind.WatchState), filterRows(LibraryQuery(), Facets()).map { it.kind })
    }

    @Test
    fun formatsWithOneValueAreNotOfferedUnlessChosen() {
        val facets = Facets(genres = f("Drama"), videoCodecs = f("hevc"), audioCodecs = f("truehd", "aac"))
        assertEquals(listOf(FilterKind.WatchState, FilterKind.Genre, FilterKind.Audio), filterRows(LibraryQuery(), facets).map { it.kind })
        val chosen = filterRows(LibraryQuery(videoCodec = "hevc"), facets).map { it.kind }
        assertEquals(listOf(FilterKind.WatchState, FilterKind.Genre, FilterKind.Video, FilterKind.Audio), chosen)
    }

    @Test
    fun decadesAndChannelsAreNewestAndMostFirst() {
        val rows = filterRows(LibraryQuery(), Facets(decades = f("1990", "2020", "2010"), audioChannels = f("2", "8", "6")))
        assertEquals(listOf("2020", "2010", "1990"), rows.first { it.kind == FilterKind.Decade }.values)
        assertEquals(listOf("8", "6", "2"), rows.first { it.kind == FilterKind.Channels }.values)
    }

    @Test
    fun aChosenValueStaysInItsListWhenTheLibraryNoLongerHasIt() {
        val row = filterRows(LibraryQuery(dynamicRange = "hlg"), Facets(dynamicRanges = f("hdr10", "sdr"))).first { it.kind == FilterKind.Hdr }
        assertEquals(listOf("hdr10", "sdr", "hlg"), row.values)
        assertEquals("hlg", row.chosen)
    }

    @Test
    fun settingAFilterChangesOnlyIt() {
        val q = LibraryQuery(sort = "added", genre = "Drama")
        assertEquals(q.copy(decade = 1990), q.with(FilterKind.Decade, "1990"))
        assertEquals(q.copy(audioChannels = 6), q.with(FilterKind.Channels, "6"))
        assertNull(q.with(FilterKind.Genre, null).genre)
    }

    @Test
    fun aWatchStatusTurnsUnwatchedOnlyOff() {
        val q = LibraryQuery(unwatched = true).with(FilterKind.WatchState, "played")
        assertEquals("played", q.watchState)
        assertEquals(false, q.unwatched)
    }
}
