package org.arcmediaserver.android.ui.link

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.SharedTvLink
import org.arcmediaserver.android.data.SharedTvLinkAttempt
import org.arcmediaserver.android.data.SharedTvPoll
import org.arcmediaserver.android.ui.launch.Destination
import java.io.IOException

internal sealed interface SharedLinkUi {
    data object Starting : SharedLinkUi
    data object Expired : SharedLinkUi
    data object Failed : SharedLinkUi
    data class Waiting(val code: String, val verification: String) : SharedLinkUi
    data class Confirm(val origin: String, val connecting: Boolean = false) : SharedLinkUi
    data class Complete(val destination: Destination) : SharedLinkUi
}

internal class SharedTvLinkViewModel(private val container: AppContainer) : ViewModel() {
    private val link = SharedTvLink("https://link-staging.arcmediaserver.org".toHttpUrl())
    private val _state = MutableStateFlow<SharedLinkUi>(SharedLinkUi.Starting)
    val state: StateFlow<SharedLinkUi> = _state
    private var job: Job? = null
    private var attempt: SharedTvLinkAttempt? = null
    private var offer: SharedTvPoll.Offered? = null

    fun start() {
        if (_state.value is SharedLinkUi.Complete) return
        cancel()
        _state.value = SharedLinkUi.Starting
        job = viewModelScope.launch {
            try {
                val created = link.start(container.deviceName)
                attempt = created
                _state.value = SharedLinkUi.Waiting(created.pairing.code, created.verification)
                val interval = created.pairing.interval * 1000L
                val deadline = SystemClock.elapsedRealtime() + created.pairing.expiresIn * 1000L
                var wait = interval
                var failures = 0
                while (SystemClock.elapsedRealtime() < deadline) {
                    delay(minOf(wait, maxOf(0L, deadline - SystemClock.elapsedRealtime())))
                    if (SystemClock.elapsedRealtime() >= deadline) break
                    val result = try {
                        link.poll(created).also { failures = 0 }
                    } catch (e: IOException) {
                        if (++failures >= 3) throw e
                        wait = maxOf(interval, 10_000L)
                        continue
                    }
                    when (result) {
                        SharedTvPoll.Waiting -> wait = interval
                        SharedTvPoll.SlowDown -> wait = maxOf(interval * 2, 60_000L)
                        SharedTvPoll.Expired -> break
                        is SharedTvPoll.Offered -> {
                            offer = result
                            _state.value = SharedLinkUi.Confirm(result.server.toString().removeSuffix("/"))
                            return@launch
                        }
                    }
                }
                attempt = null
                _state.value = SharedLinkUi.Expired
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    fun connect() {
        val current = _state.value as? SharedLinkUi.Confirm ?: return
        if (current.connecting) return
        val tv = attempt ?: return
        val approved = offer ?: return
        _state.value = current.copy(connecting = true)
        job = viewModelScope.launch {
            try {
                val claim = link.claim(tv, approved)
                val status = link.directApi(approved.server, claim.token).authStatus()
                if (!status.signedIn || (status.friend && status.profile == null)) {
                    throw IOException("Arc session was not accepted")
                }
                container.deviceLogs.clear()
                container.session.server = approved.server
                container.session.token = claim.token
                container.session.rememberSharedLanRoute(claim.serverId, claim.localProxyIp)
                container.searchSharedLan()
                container.session.profileId = status.profile?.id
                container.session.automaticProfileId = status.profile?.takeIf {
                    !status.friend && !status.passwordSession && !it.hasPin
                }?.id
                attempt = null
                offer = null
                ArcLog.Android.info("signed in with a shared TV code")
                _state.value = SharedLinkUi.Complete(if (status.profile == null) Destination.Profiles else Destination.Home)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        attempt = null
        offer = null
    }

    private fun failed(e: Exception) {
        attempt = null
        offer = null
        ArcLog.Android.warn("shared TV linking failed: ${e.javaClass.simpleName}")
        _state.value = SharedLinkUi.Failed
    }
}
