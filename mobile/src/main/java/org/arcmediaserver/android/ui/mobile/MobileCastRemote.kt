package org.arcmediaserver.android.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.arcmediaserver.android.R
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.text
import org.arcmediaserver.android.ui.details.clock
import org.arcmediaserver.android.ui.theme.ArcColors

/**
 * The phone while a Chromecast plays: what's playing and where, with the web's cast controls in
 * the same order (the slider, back 10 seconds, play or pause, forward 10 seconds, Stop Casting).
 */
@Composable
fun CastRemote(
    state: CastUiState,
    title: String,
    subtitle: String?,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit,
    onClose: () -> Unit,
) {
    // Where the thumb is while it's dragged; the device goes there on release.
    var dragMs by remember { mutableStateOf<Long?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        IconButton(onClick = onClose, modifier = Modifier.safeDrawingPadding().padding(8.dp)) {
            Icon(ArcIcons.ArrowLeft, contentDescription = stringResource(R.string.player_close_player), tint = Color.White)
        }
        Column(
            Modifier.align(Alignment.Center).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp).widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The error takes the icon's room, so everything still fits a phone held sideways.
            if (state.problem == null) {
                Icon(ArcIcons.Cast, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
                Spacer(Modifier.size(8.dp))
            }
            Text(
                state.device?.let { stringResource(R.string.cast_playing_on, it) } ?: stringResource(R.string.cast_connecting),
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f),
            )
            if (state.fellBack) {
                Text(
                    stringResource(R.string.cast_fallback, state.device ?: stringResource(R.string.cast_this_chromecast)),
                    style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f), textAlign = TextAlign.Center,
                )
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            state.problem?.let { problem ->
                Text(problem.text(), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Error, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
            val duration = state.durationMs.coerceAtLeast(1)
            val shown = dragMs ?: state.positionMs
            Slider(
                value = (shown.toFloat() / duration).coerceIn(0f, 1f),
                onValueChange = { dragMs = (it * duration).toLong() },
                onValueChangeFinished = { dragMs?.let(onSeekTo); dragMs = null },
                enabled = !state.busy && state.durationMs > 0,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(clock(shown), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.weight(1f))
                if (state.durationMs > 0) Text(clock(state.durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSeekBy(-10_000) }, enabled = !state.busy, modifier = Modifier.size(56.dp)) {
                    Icon(ArcIcons.RotateCcw, contentDescription = stringResource(R.string.mobile_player_back_10), tint = Color.White, modifier = Modifier.size(28.dp))
                }
                // The main control: white with black, as Arc's chosen controls.
                Box(Modifier.size(64.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape).clickable(enabled = !state.busy, onClick = onTogglePlay), contentAlignment = Alignment.Center) {
                    if (state.busy && state.problem == null) CircularProgressIndicator(Modifier.size(28.dp), color = Color.Black, strokeWidth = 3.dp)
                    else Icon(
                        if (state.paused) ArcIcons.Play else ArcIcons.Pause,
                        contentDescription = stringResource(if (state.paused) R.string.player_play else R.string.player_pause),
                        tint = Color.Black, modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = { onSeekBy(10_000) }, enabled = !state.busy, modifier = Modifier.size(56.dp)) {
                    Icon(ArcIcons.RotateCw, contentDescription = stringResource(R.string.mobile_player_forward_10), tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.problem != null) OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.cast_retry), color = Color.White) }
                OutlinedButton(onClick = onStop) { Text(stringResource(R.string.cast_stop), color = Color.White) }
            }
        }
    }
}

@Composable
private fun CastProblem.text(): String = when (this) {
    CastProblem.LocalOnly -> stringResource(R.string.cast_local_only)
    CastProblem.Lost -> stringResource(R.string.cast_lost)
    is CastProblem.Refused -> stringResource(R.string.cast_play_code, code)
    is CastProblem.Failed -> error.text()
}

/** Which Chromecast to play on, from the player's Cast button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastPicker(devices: List<CastDevice>, onPick: (CastDevice) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ArcColors.Surface) {
        CastPickerBody(devices, onPick = { onDismiss(); onPick(it) })
    }
}

@Composable
fun CastPickerBody(devices: List<CastDevice>, onPick: (CastDevice) -> Unit) {
    Column(Modifier.padding(bottom = 24.dp)) {
        Text(stringResource(R.string.cast_pick_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        if (devices.isEmpty()) {
            Text(stringResource(R.string.cast_searching), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
        }
        devices.forEach { d ->
            ListItem(
                headlineContent = { Text(d.name) },
                supportingContent = d.description?.let { { Text(it, color = ArcColors.Muted) } },
                leadingContent = { Icon(ArcIcons.Cast, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = ArcColors.Surface),
                modifier = Modifier.clickable { onPick(d) },
            )
        }
    }
}
