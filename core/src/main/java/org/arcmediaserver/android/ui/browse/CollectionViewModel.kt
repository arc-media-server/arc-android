package org.arcmediaserver.android.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.CollectionPage
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.ui.components.LoadState
import org.arcmediaserver.android.ui.components.toUiError

class CollectionViewModel(private val container: AppContainer, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<CollectionPage>>(LoadState.Loading)
    val state: StateFlow<LoadState<CollectionPage>> = _state

    /** Whether this server keeps play queues (Play and Shuffle go through one). */
    private val _canQueue = MutableStateFlow(false)
    val canQueue: StateFlow<Boolean> = _canQueue

    init {
        load()
        viewModelScope.launch { _canQueue.value = container.queues.supported() }
    }

    /**
     * Plays the collection through Arc's play queue, in its order or shuffled, as the web's: Arc
     * puts a show's episodes in its place, and Shuffle then mixes up everything after the first.
     */
    fun play(shuffle: Boolean, onPlay: (Item, String) -> Unit) {
        val page = (_state.value as? LoadState.Ready)?.value ?: return
        if (page.items.isEmpty()) return
        viewModelScope.launch {
            val first = container.queues.playAll(page.items.map { it.id }, shuffle)
            if (first?.item == null) {
                ArcLog.Android.warn("playing a collection failed (shuffle=$shuffle)")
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
                LoadState.Ready(api.collection(id))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ArcLog.Android.warn("collection failed to load: ${e.javaClass.simpleName}")
                LoadState.Failed(e.toUiError())
            }
        }
    }
}
