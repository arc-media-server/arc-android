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
import org.arcmediaserver.android.data.Facets
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.requestWhenReady
import org.arcmediaserver.android.ui.components.Popover
import org.arcmediaserver.android.ui.components.PopoverItem
import org.arcmediaserver.android.ui.components.PopoverPlace
import org.arcmediaserver.android.ui.theme.ArcColors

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
