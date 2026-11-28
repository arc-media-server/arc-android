package org.arcmediaserver.android.ui.server

import androidx.compose.foundation.layout.size
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.display
import org.arcmediaserver.android.data.normalizeServerAddress
import org.arcmediaserver.android.ui.components.UiError
import org.arcmediaserver.android.ui.components.text
import org.arcmediaserver.android.ui.components.toUiError

sealed interface ServerProblem {
    data object Invalid : ServerProblem
    data object NotArc : ServerProblem
    data class Failed(val error: UiError) : ServerProblem
}

data class ServerUiState(
    val address: String = "",
    val checking: Boolean = false,
    val problem: ServerProblem? = null,
    val connected: Boolean = false,
    /** Arc servers found on the home network; [scanning] while it looks. */
    val found: List<org.arcmediaserver.android.data.FoundServer> = emptyList(),
    val scanning: Boolean = false,
    /** Whether a home network could be searched at all (false off Wi-Fi/Ethernet, or on a public one). */
    val canScan: Boolean = true,
)

class ServerViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(ServerUiState(address = container.session.server?.display().orEmpty()))
    val state: StateFlow<ServerUiState> = _state

    fun edit(text: String) = _state.update { it.copy(address = text, problem = null) }

    fun navigated() = _state.update { it.copy(connected = false) }

    init {
        scan()
    }

    /**
     * Looks for Arc on the home network (`GET /discover` on Arc's port across this TV's /24), so
     * it can be chosen rather than typed, as Plex finds its servers.
     */
    fun scan() {
        if (_state.value.scanning) return
        val local = homeAddress()
        if (local == null) {
            _state.update { it.copy(canScan = false, scanning = false) }
            return
        }
        val hosts = org.arcmediaserver.android.data.Discovery.candidates(local.first, local.second)
        _state.update { it.copy(scanning = true, canScan = true, found = emptyList()) }
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            val all = org.arcmediaserver.android.data.Discovery.scan(hosts, okhttp3.OkHttpClient()) { found ->
                _state.update { s -> s.copy(found = (s.found + found).sortedBy { it.name.lowercase() }) }
            }
            ArcLog.Android.info("server discovery: ${all.size} found among ${hosts.size} addresses in ${System.currentTimeMillis() - started} ms")
            _state.update { it.copy(scanning = false) }
        }
    }

    /** Connects to a server found on the network. */
    fun choose(server: org.arcmediaserver.android.data.FoundServer) {
        _state.update { it.copy(address = server.address, problem = null) }
        connect()
    }

    /** This TV's private IPv4 address and network prefix, from the active network's link. */
    private fun homeAddress(): Pair<ByteArray, Int>? = try {
        val cm = container.appContext.getSystemService(android.net.ConnectivityManager::class.java)
        val link = cm?.getLinkProperties(cm.activeNetwork)
        link?.linkAddresses
            ?.firstOrNull { it.address is java.net.Inet4Address && !it.address.isLoopbackAddress && org.arcmediaserver.android.data.Discovery.isPrivate(it.address.address) }
            ?.let { it.address.address to it.prefixLength }
    } catch (e: Exception) {
        ArcLog.Android.debug("server discovery: no network address (${e.javaClass.simpleName})")
        null
    }

    fun connect() {
        val url = normalizeServerAddress(_state.value.address)
        if (url == null) {
            _state.update { it.copy(problem = ServerProblem.Invalid) }
            return
        }
        _state.update { it.copy(checking = true, problem = null) }
        viewModelScope.launch {
            val problem = try {
                val health = container.apiFor(url).health()
                if (health.apiVersion < 1) ServerProblem.NotArc else null.also {
                    ArcLog.Android.info("connected to ${health.name} ${health.version} (API v${health.apiVersion})")
                    if (container.session.server != url) container.deviceLogs.clear()
                    container.session.server = url
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // A web page that isn't Arc answers health with HTML (or 404).
                if (e.toUiError() == UiError.Unexpected || (e as? org.arcmediaserver.android.data.ApiException)?.status == 404) ServerProblem.NotArc
                else ServerProblem.Failed(e.toUiError())
            }
            _state.update { it.copy(checking = false, problem = problem, connected = problem == null) }
        }
    }
}
