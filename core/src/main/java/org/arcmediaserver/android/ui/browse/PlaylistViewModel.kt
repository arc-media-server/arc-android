package org.arcmediaserver.android.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.PlaylistPage
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.components.toUiError

class PlaylistViewModel(private val container: AppContainer, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<PlaylistPage>>(LoadState.Loading)
    val state: StateFlow<LoadState<PlaylistPage>> = _state

    /** Whether this server keeps play queues (Play and Shuffle go through one). */
    private val _canQueue = MutableStateFlow(false)
    val canQueue: StateFlow<Boolean> = _canQueue

    init {
        load()
        viewModelScope.launch { _canQueue.value = container.queues.supported() }
    }

    /** Plays the playlist through a queue: in order, Arc snapshots the playlist itself; shuffled, its titles go in mixed up. */
    fun play(shuffle: Boolean, onPlay: (Item, String) -> Unit) {
        val page = (_state.value as? LoadState.Ready)?.value ?: return
        if (page.entries.isEmpty()) return
        viewModelScope.launch {
            val first = container.queues.playAll(page.entries.map { it.item.id }, shuffle, playlistId = id)
            if (first?.item == null) {
                ArcLog.Android.warn("playing a playlist failed (shuffle=$shuffle)")
                return@launch
            }
            onPlay(first.item, first.id)
        }
    }

    fun load() {
        val api = container.api() ?: return
        _state.value = LoadState.Loading
        viewModelScope.launch {
            _state.value = try {
                LoadState.Ready(api.playlist(id))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ArcLog.Android.warn("playlist failed to load: ${e.javaClass.simpleName}")
                LoadState.Failed(e.toUiError())
            }
        }
    }
}
