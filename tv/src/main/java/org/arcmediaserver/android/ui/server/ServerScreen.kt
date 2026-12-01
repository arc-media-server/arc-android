package org.arcmediaserver.android.ui.server

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.ui.components.requestWhenReady
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.display
import org.arcmediaserver.android.data.normalizeServerAddress
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.components.Spinner
import org.arcmediaserver.android.ui.components.UiError
import org.arcmediaserver.android.ui.components.text
import org.arcmediaserver.android.ui.components.toUiError
import org.arcmediaserver.android.ui.theme.ArcColors

@Composable
fun ServerRoute(onConnected: () -> Unit, onSharedLink: (() -> Unit)? = null) {
    val vm = arcViewModel { ServerViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.connected) {
        if (state.connected) {
            vm.navigated()
            onConnected()
        }
    }
    ServerScreen(state, onEdit = vm::edit, onConnect = vm::connect, onChoose = vm::choose, onScan = vm::scan, onSharedLink = onSharedLink)
}
@Composable
fun ServerScreen(
    state: ServerUiState,
    onEdit: (String) -> Unit,
    onConnect: () -> Unit,
    onChoose: (org.arcmediaserver.android.data.FoundServer) -> Unit = {},
    onScan: () -> Unit = {},
    onSharedLink: (() -> Unit)? = null,
) {
    val fieldFocus = remember { FocusRequester() }
    val firstFound = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(ArcColors.Background), contentAlignment = Alignment.Center) {
        BackdropGlow()
        Column(Modifier.width(560.dp), horizontalAlignment = Alignment.Start) {
            androidx.compose.foundation.Image(painterResource(R.drawable.arc_logo), contentDescription = stringResource(R.string.app_name), modifier = Modifier.height(48.dp).aspectRatio(136.02f / 36.2f))
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.server_title), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.server_body), style = MaterialTheme.typography.bodyLarge, color = ArcColors.Muted)
            if (onSharedLink != null) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onSharedLink, enabled = !state.checking, modifier = Modifier.focusRequester(fieldFocus)) {
                    Text(stringResource(R.string.shared_tv_title))
                }
            }
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val addressFocus = if (onSharedLink == null) Modifier.focusRequester(fieldFocus) else Modifier
                AddressField(state.address, onEdit, onConnect, Modifier.weight(1f).then(addressFocus))
                Button(onClick = onConnect, enabled = !state.checking) {
                    Text(stringResource(if (state.checking) R.string.server_checking else R.string.server_connect))
                }
            }
            Spacer(Modifier.height(14.dp))
            val problem = state.problem
            when {
                state.checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Spinner(size = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.server_checking), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted)
                }
                problem != null -> Text(
                    when (problem) {
                        ServerProblem.Invalid -> stringResource(R.string.server_invalid)
                        ServerProblem.NotArc -> stringResource(R.string.server_not_arc)
                        is ServerProblem.Failed -> problem.error.text()
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = ArcColors.Error,
                )
                else -> Text(stringResource(R.string.server_port_note), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Subtle)
            }
            if (state.canScan) {
                Spacer(Modifier.height(28.dp))
                FoundOnNetwork(state, onChoose, onScan, firstFound)
            }
        }
    }
    LaunchedEffect(Unit) { fieldFocus.requestWhenReady() }
    // The first server found takes the focus, unless an address is being typed: one press of OK
    // connects (as Plex lists its servers).
    val firstId = state.found.firstOrNull()?.id
    LaunchedEffect(firstId) { if (onSharedLink == null && firstId != null && state.address.isEmpty()) firstFound.requestWhenReady() }
}
@Composable
private fun AddressField(value: String, onEdit: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        value = value,
        onValueChange = onEdit,
        singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge.copy(color = ArcColors.Foreground),
        cursorBrush = SolidColor(ArcColors.Accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = { onDone() }),
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(if (focused) ArcColors.Surface2 else ArcColors.Surface, shape)
                    .border(BorderStroke(2.dp, if (focused) ArcColors.Accent else ArcColors.Surface3), shape)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                if (value.isEmpty()) Text(stringResource(R.string.server_hint), style = MaterialTheme.typography.titleLarge, color = ArcColors.Subtle)
                inner()
            }
        },
    )
}
/** The soft accent light behind sign-in screens. */
@Composable
fun BackdropGlow() {
    org.arcmediaserver.android.ui.profiles.AuthGlow()
}
/**
 * "On your network": the Arc servers found, each a button with its name, address and version;
 * while looking, a spinner; when none answer, a note and Search Again.
 */
@Composable
private fun FoundOnNetwork(
    state: ServerUiState,
    onChoose: (org.arcmediaserver.android.data.FoundServer) -> Unit,
    onScan: () -> Unit,
    firstFound: FocusRequester,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.server_on_network), style = MaterialTheme.typography.titleMedium, color = ArcColors.Foreground)
            if (state.scanning) {
                Spacer(Modifier.width(12.dp))
                Spinner(size = 16.dp)
            }
        }
        state.found.forEachIndexed { i, server ->
            Button(
                onClick = { onChoose(server) },
                enabled = !state.checking,
                modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(firstFound) else Modifier),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(server.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        stringResource(R.string.server_found_detail, displayAddress(server.address), server.version),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    )
                }
            }
        }
        if (!state.scanning && state.found.isEmpty()) {
            Text(stringResource(R.string.server_none_found), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted)
            Button(onClick = onScan) { Text(stringResource(R.string.server_search_again)) }
        } else if (state.scanning && state.found.isEmpty()) {
            Text(stringResource(R.string.server_looking), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted)
        }
    }
}
/** "192.168.1.20" for a found server's "http://192.168.1.20:8099" (Arc's port goes without saying). */
private fun displayAddress(address: String): String = address.removePrefix("http://").removeSuffix(":${org.arcmediaserver.android.data.Discovery.PORT}")
