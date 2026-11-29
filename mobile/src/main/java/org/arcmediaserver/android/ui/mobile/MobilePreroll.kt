package org.arcmediaserver.android.ui.mobile

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.arcmediaserver.android.R
import org.arcmediaserver.android.ui.components.ArcIcons

/** The phone's Skip over a pre-roll, where Skip Intro sits in the player. */
@Composable
fun BoxScope.PhonePrerollSkip(onSkip: () -> Unit) {
    OutlinedButton(
        onClick = onSkip,
        modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(end = 24.dp, bottom = 24.dp),
        // Readable over any clip, as the TV's: a dark see-through fill with white text.
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Black.copy(alpha = 0.55f), contentColor = Color.White),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
    ) {
        Text(stringResource(R.string.player_skip_preroll))
        Spacer(Modifier.width(8.dp))
        Icon(ArcIcons.SkipForward, contentDescription = null, modifier = Modifier.size(16.dp))
    }
}
