package org.arcmediaserver.android.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ApiException
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.Profile
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.components.UiError
import org.arcmediaserver.android.ui.components.toUiError

/** Asking for a profile's PIN: whose, what's been typed, and whether the last try was wrong. */
data class PinPrompt(val profile: Profile, val digits: String = "", val wrong: Boolean = false, val checking: Boolean = false)

data class ProfilesUiState(
    val profiles: LoadState<List<Profile>> = LoadState.Loading,
    val pin: PinPrompt? = null,
    /** A failure choosing a profile (not a wrong PIN, which the PIN pad shows). */
    val error: UiError? = null,
    val needsPassword: Boolean = false,
    /** Signed in with the password: the admin profile needs no PIN (else it shows a lock, as on the web). */
    val passwordSession: Boolean = true,
    val chosen: Boolean = false,
    /** The server's name as set in Arc (e.g. "Living Room"), once this TV has learnt it. */
    val serverName: String? = null,
)

class ProfilesViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(ProfilesUiState(serverName = container.session.serverName))
    val state: StateFlow<ProfilesUiState> = _state

    init {
        load()
        learnServerName()
    }

    /**
     * Arc tells its name only once a profile is chosen: kept for this picker next time. Before
     * then (or from an older Arc) the name last learnt stays.
     */
    private fun learnServerName() {
        val api = container.api() ?: return
        container.appScope.launch {
            val name = runCatching { api.identity().name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@launch
            container.session.serverName = name
            _state.update { it.copy(serverName = name) }
        }
    }

    fun signOut(done: () -> Unit) = container.signOut(done)

    fun load() {
        val api = container.api() ?: return
        _state.update { it.copy(profiles = LoadState.Loading) }
        viewModelScope.launch {
            val result = try {
                api.authStatus().also { s -> _state.update { it.copy(passwordSession = s.passwordSession) } }.let { LoadState.Ready(it.profiles) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                LoadState.Failed(e.toUiError())
            }
            _state.update { it.copy(profiles = result) }
        }
    }

    fun choose(profile: Profile) {
        if (profile.hasPin) {
            _state.update { it.copy(pin = PinPrompt(profile), error = null, needsPassword = false) }
        } else {
            submit(profile, null)
        }
    }

    fun typeDigit(d: Char) {
        val prompt = _state.value.pin ?: return
        if (prompt.checking || prompt.digits.length >= 4) return
        val digits = prompt.digits + d
        _state.update { it.copy(pin = prompt.copy(digits = digits, wrong = false)) }
        // PINs are four digits: check as soon as the fourth is in, as Plex does.
        if (digits.length == 4) submit(prompt.profile, digits)
    }

    fun deleteDigit() {
        val prompt = _state.value.pin ?: return
        _state.update { it.copy(pin = prompt.copy(digits = prompt.digits.dropLast(1), wrong = false)) }
    }

    fun cancelPin() = _state.update { it.copy(pin = null) }

    fun navigated() = _state.update { it.copy(chosen = false, pin = null) }

    private fun submit(profile: Profile, pin: String?) {
        val api = container.api() ?: return
        _state.update { s -> s.copy(pin = s.pin?.copy(checking = true), error = null, needsPassword = false) }
        viewModelScope.launch {
            try {
                api.chooseProfile(profile.id, pin)
                container.session.profileId = profile.id
                container.profileChanged()
                learnServerName()
                _state.update { it.copy(chosen = true) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val needs = (e as? ApiException)?.needs
                when (needs) {
                    "pin" -> _state.update { s -> s.copy(pin = (s.pin ?: PinPrompt(profile)).copy(digits = "", wrong = true, checking = false)) }
                    "password" -> _state.update { it.copy(pin = null, needsPassword = true) }
                    else -> {
                        ArcLog.Android.warn("choosing a profile failed: ${e.javaClass.simpleName}")
                        _state.update { it.copy(pin = null, error = e.toUiError()) }
                    }
                }
            }
        }
    }
}
