package org.arcmediaserver.android.ui.mobile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Prefs
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.profiles.Avatar
import org.arcmediaserver.android.ui.settings.SettingsUiState
import org.arcmediaserver.android.ui.settings.SettingsViewModel
import org.arcmediaserver.android.ui.theme.ArcColors

@Composable
fun MobileSettingsRoute(onBack: () -> Unit, onSwitchProfile: () -> Unit, onSignedOut: () -> Unit, onSwitchServer: () -> Unit) {
    val vm = arcViewModel { SettingsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val container = (LocalContext.current.applicationContext as org.arcmediaserver.android.ArcApplication).container
    val downloads = container.downloads
    val access by downloads.access.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { downloads.checkAccess() }
    var quality by remember { mutableStateOf(container.session.downloadQuality) }
    val mine = rememberMyDownloads()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Signing out keeps this profile's downloads unless they're deleted (asked first, as Plex).
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    val signOut = { then: () -> Unit -> if (mine.isEmpty()) vm.signOut(then) else leaving = then }
    MobileSettingsScreen(
        state,
        onBack = onBack,
        onChange = vm::change,
        onRetry = vm::load,
        onSwitchProfile = onSwitchProfile,
        onSwitchServer = { signOut(onSwitchServer) },
        onSignOut = { signOut(onSignedOut) },
        download = access?.takeIf { it.converted && it.qualities.isNotEmpty() }?.let { a ->
            DownloadSettings(quality, a.qualities) { quality = it; container.session.downloadQuality = it }
        },
    )
    leaving?.let { then ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text(stringResource(R.string.signout_downloads_title)) },
            text = { Text(stringResource(R.string.signout_downloads_body)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    leaving = null
                    scope.launch { downloads.deleteMine(); vm.signOut(then) }
                }) { Text(stringResource(R.string.signout_downloads_delete)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { leaving = null; vm.signOut(then) }) { Text(stringResource(R.string.signout_downloads_keep)) }
            },
            containerColor = ArcColors.Surface,
        )
    }
}

/** Download Quality: [chosen] ("original" or a preset id) among Arc's [presets]. */
class DownloadSettings(val chosen: String, val presets: List<org.arcmediaserver.android.data.DownloadQuality>, val onChoose: (String) -> Unit)

@Composable
private fun qualityLabel(id: String, presets: List<org.arcmediaserver.android.data.DownloadQuality>): String {
    val p = presets.firstOrNull { it.id == id } ?: return stringResource(R.string.download_quality_original)
    val mbps = java.text.DecimalFormat("0.#").format(p.videoKbps / 1000.0)
    return stringResource(R.string.download_quality_preset, p.id, mbps)
}

/**
 * The profile and Settings, as Android's settings lists: who's watching (Switch Profile), the
 * profile's playback preferences (the same ones the TV and web change: they follow the profile
 * everywhere), the server, and About. Settings only a TV has (frame rate, passthrough) aren't here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileSettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onChange: (Prefs, Prefs, kotlinx.serialization.json.JsonObject) -> Unit,
    onRetry: () -> Unit,
    onSwitchProfile: () -> Unit,
    onSwitchServer: () -> Unit,
    onSignOut: () -> Unit,
    download: DownloadSettings? = null,
) {
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    Scaffold(
        containerColor = ArcColors.Background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(ArcIcons.ArrowLeft, contentDescription = stringResource(R.string.mobile_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ArcColors.Background),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            state.profile?.let { profile ->
                item {
                    Row(
                        profile.name,
                        stringResource(R.string.nav_switch_profile),
                        leading = { Avatar(profile, 40.dp) },
                        onClick = onSwitchProfile,
                    )
                    HorizontalDivider()
                }
            }
            item { Heading(stringResource(R.string.settings_playback)) }
            when (val p = state.prefs) {
                LoadState.Loading -> item { Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                is LoadState.Failed -> item { MobileError(p.error, onRetry) }
                is LoadState.Ready -> {
                    val prefs = p.value
                    item { Toggle(stringResource(R.string.settings_auto_play), prefs.autoPlay) { onChange(prefs, prefs.copy(autoPlay = it), buildJsonObject { put("auto_play", it) }) } }
                    item { Toggle(stringResource(R.string.settings_auto_skip), prefs.autoSkip) { onChange(prefs, prefs.copy(autoSkip = it), buildJsonObject { put("auto_skip", it) }) } }
                    item { Toggle(stringResource(R.string.settings_hide_spoilers), prefs.hideSpoilers) { onChange(prefs, prefs.copy(hideSpoilers = it), buildJsonObject { put("hide_spoilers", it) }) } }
                    item { Toggle(stringResource(R.string.settings_show_missing), prefs.showMissingEpisodes) { onChange(prefs, prefs.copy(showMissingEpisodes = it), buildJsonObject { put("show_missing_episodes", it) }) } }
                    item { Toggle(stringResource(R.string.settings_theme_music), prefs.themeMusic) { onChange(prefs, prefs.copy(themeMusic = it), buildJsonObject { put("theme_music", it) }) } }
                    item { Text(stringResource(R.string.settings_profile_note), style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                }
            }
            // This device's own: how downloads are made (only when Arc can make smaller copies).
            if (download != null) {
                item { HorizontalDivider(); Heading(stringResource(R.string.downloads_title)) }
                item { Row(stringResource(R.string.download_quality), qualityLabel(download.chosen, download.presets), onClick = { choosing = true }) }
                item { Text(stringResource(R.string.download_quality_note), style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            }
            if (state.failed) item { Text(stringResource(R.string.settings_save_failed), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Error, modifier = Modifier.padding(16.dp)) }
            item { HorizontalDivider(); Heading(stringResource(R.string.settings_server)) }
            item { Row(state.health?.name?.takeIf { it.isNotBlank() } ?: state.serverName ?: state.address.orEmpty(), state.address, onClick = onSwitchServer, trailing = stringResource(R.string.mobile_settings_change)) }
            item { Row(stringResource(R.string.nav_sign_out), stringResource(R.string.mobile_settings_sign_out_note), onClick = onSignOut) }
            item { HorizontalDivider(); Heading(stringResource(R.string.settings_about)) }
            item { Row(stringResource(R.string.mobile_about_app_name), stringResource(R.string.about_version, version)) }
            state.health?.version?.let { v -> item { Row(stringResource(R.string.about_arc_version), v) } }
            item { Text(stringResource(R.string.about_credit), style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted, modifier = Modifier.padding(16.dp)) }
        }
    }
    if (choosing && download != null) {
        val ids = listOf(org.arcmediaserver.android.data.SessionStore.ORIGINAL) + download.presets.map { it.id }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.download_quality)) },
            text = {
                Column {
                    ids.forEach { id ->
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().clickable { download.onChoose(id); choosing = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(
                                selected = id == download.chosen || (id == org.arcmediaserver.android.data.SessionStore.ORIGINAL && download.presets.none { it.id == download.chosen }),
                                onClick = null,
                                colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = ArcColors.Foreground),
                            )
                            Text(qualityLabel(id, download.presets), modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            containerColor = ArcColors.Surface,
        )
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = ArcColors.Muted, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp))

@Composable
private fun Row(title: String, sub: String?, leading: (@Composable () -> Unit)? = null, trailing: String? = null, onClick: (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = sub?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        leadingContent = leading,
        trailingContent = trailing?.let { { Text(it, style = MaterialTheme.typography.labelLarge) } },
        colors = ListItemDefaults.colors(containerColor = ArcColors.Background),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

@Composable
private fun Toggle(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = {
            Switch(
                checked = on, onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedThumbColor = ArcColors.OnAccent, checkedTrackColor = ArcColors.Foreground),
            )
        },
        colors = ListItemDefaults.colors(containerColor = ArcColors.Background),
        modifier = Modifier.clickable { onChange(!on) },
    )
}
