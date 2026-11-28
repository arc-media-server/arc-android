package org.arcmediaserver.android.ui.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.LinkPoll
import org.arcmediaserver.android.data.display
import org.arcmediaserver.android.ui.components.UiError
import org.arcmediaserver.android.ui.components.toUiError
import org.arcmediaserver.android.ui.launch.Destination
import org.arcmediaserver.android.ui.launch.whereNext

data class SignInUiState(
    val server: String = "",
    val code: String? = null,
    val renewed: Boolean = false,
    val error: UiError? = null,
    val done: Destination? = null,
)

/**
 * The TV sign-in code flow (docs/API.md, "On a TV, with a code"): show a code, ask every few
 * seconds whether someone entered it in Arc, and keep the device token it gives.
 */
class SignInViewModel(private val container: AppContainer, private val pollEveryMs: Long = 3_000) : ViewModel() {
    private val _state = MutableStateFlow(SignInUiState(server = container.session.server?.display().orEmpty()))
    val state: StateFlow<SignInUiState> = _state
    private var job: Job? = null

    init {
        start()
    }

    fun start(renewed: Boolean = false) {
        job?.cancel()
        val api = container.api() ?: return
        _state.update { it.copy(code = null, error = null, renewed = renewed) }
        job = viewModelScope.launch {
            try {
                val link = api.startLink(container.deviceName)
                _state.update { it.copy(code = link.code) }
                var failures = 0
                while (true) {
                    delay(pollEveryMs)
                    val answer = try {
                        api.pollLink(link.poll).also { failures = 0 }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        // A blip on the network is retried quietly; a few in a row are shown.
                        if (++failures >= 3) throw e
                        continue
                    }
                    when (answer) {
                        LinkPoll.Waiting -> Unit
                        LinkPoll.Expired -> {
                            ArcLog.Android.info("sign-in code ran out; asking for a new one")
                            start(renewed = true)
                            return@launch
                        }
                        is LinkPoll.Approved -> {
                            container.session.token = answer.token
                            ArcLog.Android.info("signed in with a TV code")
                            _state.update { it.copy(done = whereNext(container)) }
                            return@launch
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ArcLog.Android.warn("TV sign-in failed: ${e.javaClass.simpleName}")
                _state.update { it.copy(error = e.toUiError()) }
            }
        }
    }
}
