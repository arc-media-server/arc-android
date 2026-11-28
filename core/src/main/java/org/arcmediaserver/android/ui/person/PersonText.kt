package org.arcmediaserver.android.ui.person

import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.arcmediaserver.android.data.PersonCredit
import org.arcmediaserver.android.data.PersonRows
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.PersonPage

fun initials(name: String) = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

@Composable
private fun roleName(role: String): String? = when (role) {
    "actor" -> stringResource(R.string.person_role_actor)
    "director" -> stringResource(R.string.person_role_director)
    "writer" -> stringResource(R.string.person_role_writer)
    "creator" -> stringResource(R.string.person_role_creator)
    else -> null
}

/** "Acting · 14 titles in your libraries". */
@Composable
fun summary(page: PersonPage): String {
    val count = PersonRows.titleCount(page)
    val titles = pluralStringResource(R.plurals.person_in_libraries, count, count)
    val known = when (PersonRows.mainRole(page)) {
        "actor" -> stringResource(R.string.person_known_actor)
        "director" -> stringResource(R.string.person_known_director)
        "writer" -> stringResource(R.string.person_known_writer)
        "creator" -> stringResource(R.string.person_known_creator)
        else -> null
    }
    return if (known != null) stringResource(R.string.person_summary, known, titles) else titles
}

/** "Heat (1995) · as Neil McCauley" or "Heat (1995) · Director". */
@Composable
fun partLine(c: PersonCredit, kind: PersonRows.Kind): String {
    val year = c.item.year
    val title = if (year != null && year > 0) stringResource(R.string.person_title_year, c.item.title, year) else c.item.title
    val part = when (val p = PersonRows.part(c, kind)) {
        is PersonRows.Part.Character -> stringResource(R.string.person_part_as, p.name)
        is PersonRows.Part.Roles -> p.roles.mapNotNull { roleName(it) }.joinToString(", ").ifEmpty { null }
    }
    return listOfNotNull(title, part).joinToString(" · ")
}

@Composable
fun rowTitle(kind: PersonRows.Kind): String = stringResource(
    when (kind) {
        PersonRows.Kind.Movies -> R.string.person_row_movies
        PersonRows.Kind.Shows -> R.string.person_row_shows
        PersonRows.Kind.Crew -> R.string.person_row_crew
    },
)
