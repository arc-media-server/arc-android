package org.arcmediaserver.android.ui.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.Prefs
import org.arcmediaserver.android.ui.components.toUiError
import org.arcmediaserver.android.ui.components.LoadState

data class SettingsUiState(
    val prefs: LoadState<Prefs> = LoadState.Loading,
    val serverName: String? = null,
    /** Who's watching, shown beside the list as tvOS's Settings shows its icon. */
    val profile: org.arcmediaserver.android.data.Profile? = null,
    val automaticProfileId: String? = null,
    /** About: the server's name and versions (GET /health). */
    val health: org.arcmediaserver.android.data.Health? = null,
    /** About: the server's address (scheme, host and port only). */
    val address: String? = null,
    /** About: whether this TV reached Arc from its home network. */
    val local: Boolean? = null,
    /** A change Arc couldn't save (it was put back). */
    val failed: Boolean = false,
    /** This TV: Match Frame Rate and Audio Passthrough (Auto), kept on the device. */
    val matchFrameRate: Boolean = true,
    val audioPassthrough: Boolean = true,
    /** Android 12 and later: matching follows the TV's own Match content frame rate setting. */
    val systemFrameRate: Boolean = android.os.Build.VERSION.SDK_INT >= 31,
    val detailedLogs: Boolean = false,
    val sendingLogs: Boolean = false,
    @StringRes val logStatus: Int? = null,
)

/** The profile's playback and subtitle preferences (GET/PATCH /me/prefs), shared with every Arc app. */
class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(
        SettingsUiState(
            serverName = container.session.serverName,
            detailedLogs = container.deviceLogs.detailed(),
            automaticProfileId = container.session.automaticProfileId,
            matchFrameRate = container.session.matchFrameRate,
            audioPassthrough = container.session.audioPassthrough,
            address = container.session.server?.let { "${it.scheme}://${it.host}:${it.port}" },
        ),
    )
    val state: StateFlow<SettingsUiState> = _state

    init {
        load()
        val api = container.api()
        if (api != null) {
            // The profile beside the list, and About's server details: either missing leaves its part out.
            viewModelScope.launch {
                runCatching { api.authStatus() }
                    .onSuccess { s -> _state.update { it.copy(profile = s.profile, local = s.local) } }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; ArcLog.Android.debug("settings: sign-in status didn't load: ${it.javaClass.simpleName}") }
            }
            viewModelScope.launch {
                runCatching { api.health() }
                    .onSuccess { h -> _state.update { it.copy(health = h) } }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; ArcLog.Android.debug("settings: server details didn't load: ${it.javaClass.simpleName}") }
            }
        }
    }

    fun load() {
        val api = container.api() ?: return
        _state.update { it.copy(prefs = LoadState.Loading) }
        viewModelScope.launch {
            val result = try {
                LoadState.Ready(api.prefs().also { container.applyPrefs(it) })
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ArcLog.Android.warn("settings failed to load: ${e.javaClass.simpleName}")
                LoadState.Failed(e.toUiError())
            }
            _state.update { it.copy(prefs = result) }
        }
    }

    /** Shows [after] at once and saves [changes]; if Arc can't, puts [before] back. */
    fun change(before: Prefs, after: Prefs, changes: JsonObject) {
        val api = container.api() ?: return
        _state.update { it.copy(prefs = LoadState.Ready(after), failed = false) }
        container.applyPrefs(after)
        viewModelScope.launch {
            try {
                api.updatePrefs(changes)
                ArcLog.Android.info("settings: saved ${changes.keys.joinToString()}")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ArcLog.Android.warn("settings: saving ${changes.keys.joinToString()} failed: ${e.javaClass.simpleName}")
                _state.update { it.copy(prefs = LoadState.Ready(before), failed = true) }
                container.applyPrefs(before)
            }
        }
    }

    fun setAutomaticSignIn(enabled: Boolean) {
        val profile = _state.value.profile?.takeUnless { it.hasPin } ?: return
        val id = if (enabled) profile.id else null
        container.session.automaticProfileId = id
        _state.update { it.copy(automaticProfileId = id) }
    }

    fun refreshDetailedLogs() {
        _state.update { it.copy(detailedLogs = container.deviceLogs.detailed()) }
    }

    fun toggleDetailedLogs() {
        container.deviceLogs.setDetailed(!container.deviceLogs.detailed())
        refreshDetailedLogs()
    }

    fun sendLogs() {
        if (_state.value.sendingLogs) return
        _state.update { it.copy(sendingLogs = true, logStatus = null) }
        viewModelScope.launch {
            val status = sendDiagnosticLogs(container)
            _state.update { it.copy(sendingLogs = false, logStatus = status) }
        }
    }

    fun setMatchFrameRate(enabled: Boolean) {
        container.session.matchFrameRate = enabled
        _state.update { it.copy(matchFrameRate = enabled) }
        ArcLog.Android.info("settings: match frame rate ${if (enabled) "on" else "off"}")
    }

    /** Takes effect from the next title played: what Arc is told this TV plays changes with it. */
    fun setAudioPassthrough(enabled: Boolean) {
        container.session.audioPassthrough = enabled
        _state.update { it.copy(audioPassthrough = enabled) }
        ArcLog.Android.info("settings: audio passthrough ${if (enabled) "auto" else "off"}")
    }

    fun signOut(done: () -> Unit) = container.signOut(done)
}
