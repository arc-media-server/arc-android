package org.arcmediaserver.android.ui.launch

import org.arcmediaserver.android.data.display
import org.arcmediaserver.android.ui.components.UiError
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ApiException
import org.arcmediaserver.android.data.launchProfile
import org.arcmediaserver.android.data.DeviceLogs
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.components.toUiError

/** Where the app goes next, from what it knows about the server and the sign-in. */
enum class Destination { Server, SignIn, Profiles, Home }

/** Asks Arc whether this TV is still signed in, and as whom. */
suspend fun whereNext(container: AppContainer, fresh: Boolean = false): Destination {
    val api = container.api() ?: return Destination.Server
    if (container.session.token == null) return Destination.SignIn
    val status = api.authStatus()
    if (!status.signedIn) {
        ArcLog.Android.info("this TV's sign-in is no longer valid; asking for a new code")
        container.session.token = null
        container.deviceLogs.clear()
        return Destination.SignIn
    }
    if (status.friend) {
        container.session.profileId = status.profile?.id
        return Destination.Home
    }

    val automaticId = container.session.automaticProfileId
    val selected = launchProfile(status, automaticId, fresh)
    if (selected != null) {
        val chosen = if (selected.id == status.profile?.id) true else try {
            api.chooseProfile(selected.id, pin = null)
            true
        } catch (e: ApiException) {
            if (e.status !in 400..499) throw e
            ArcLog.Android.warn("automatic profile sign-in failed (HTTP ${e.status})")
            false
        }
        if (chosen) {
            container.session.profileId = selected.id
            if (fresh && selected.id == automaticId) {
                ArcLog.Android.info("signing in automatically as the saved profile")
                container.deviceLogs.record(DeviceLogs.Level.info, DeviceLogs.Event.automatic_sign_in)
            }
            return Destination.Home
        }
    }
    container.session.profileId = null
    if (fresh) {
        if (status.profile != null) api.leaveProfile()
        ArcLog.Android.info("starting at Who's watching")
        container.deviceLogs.record(DeviceLogs.Level.info, DeviceLogs.Event.profile_picker)
    }
    return Destination.Profiles
}

class LaunchViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<Destination>>(LoadState.Loading)
    val state: StateFlow<LoadState<Destination>> = _state

    private val _retrying = MutableStateFlow(false)
    /** Trying again while the "can't connect" screen stays up (it doesn't flash back to the logo). */
    val retrying: StateFlow<Boolean> = _retrying
    private var failures = 0

    /** The server this TV connects to, for the "can't connect" screen. */
    val serverName: String? get() = container.session.serverName
    val serverAddress: String? get() = container.session.server?.display()

    init {
        load()
    }

    /** Asks Arc where to go; [quiet] keeps the error up while trying again (automatic or Retry). */
    fun load(quiet: Boolean = _state.value is LoadState.Failed) {
        if (_retrying.value) return
        if (quiet) _retrying.value = true else _state.value = LoadState.Loading
        viewModelScope.launch {
            val next = try {
                LoadState.Ready(whereNext(container, fresh = true))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                LoadState.Failed(e.toUiError())
            }
            if (next is LoadState.Failed) {
                failures++
                // Once when it starts failing; the automatic tries after that only at debug.
                if (failures == 1) ArcLog.Android.warn("can't connect to Arc at launch: ${next.error.javaClass.simpleName}")
                else ArcLog.Android.debug("still can't connect to Arc (try $failures)")
            } else if (failures > 0) {
                ArcLog.Android.info("connected to Arc after ${failures + 1} tries")
                failures = 0
            }
            _state.value = next
            _retrying.value = false
        }
    }
}

/** Whether a launch failure is worth trying again by itself: the server down, slow or failing. */
fun retriesItself(error: UiError): Boolean = when (error) {
    UiError.Unreachable, UiError.Timeout -> true
    is UiError.Server -> error.status >= 500 || error.status == 0
    else -> false
}

/** Seconds between automatic tries while the server can't be reached (Plex keeps trying too). */
const val RETRY_EVERY_SECONDS = 10
