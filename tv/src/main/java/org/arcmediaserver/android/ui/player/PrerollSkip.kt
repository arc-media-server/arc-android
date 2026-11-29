package org.arcmediaserver.android.ui.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import org.arcmediaserver.android.R
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.requestWhenReady

/** The TV's Skip over a pre-roll: focused, at the bottom right, as the web's. */
@Composable
fun BoxScope.TvPrerollSkip(onSkip: () -> Unit) {
    val focus = remember { FocusRequester() }
    Button(
        onClick = onSkip,
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 48.dp).focusRequester(focus),
        colors = ButtonDefaults.colors(
            containerColor = Color.Black.copy(alpha = 0.55f), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_skip_preroll), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Icon(ArcIcons.SkipForward, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
    LaunchedEffect(onSkip) { focus.requestWhenReady() }
}
