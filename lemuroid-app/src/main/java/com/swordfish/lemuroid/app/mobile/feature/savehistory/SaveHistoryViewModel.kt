package com.swordfish.lemuroid.app.mobile.feature.savehistory

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.gitHubProblem
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.savesync.github.GitHubProblem
import com.swordfish.lemuroid.lib.savesync.github.GitHubSaveSync
import com.swordfish.lemuroid.lib.savesync.github.SavedCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SaveHistoryViewModel(
    private val gameId: Int,
    private val retrogradeDb: RetrogradeDatabase,
    private val gitHubSaveSync: GitHubSaveSync,
) : ViewModel() {
    class Factory(
        private val gameId: Int,
        private val retrogradeDb: RetrogradeDatabase,
        private val gitHubSaveSync: GitHubSaveSync,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SaveHistoryViewModel(gameId, retrogradeDb, gitHubSaveSync) as T
    }

    data class State(
        val game: Game? = null,
        /** Which of the four state slots is shown, or null for the in-game save. */
        val slot: Int? = null,
        /** Whether this game has slots, and they are synced. */
        val hasSlots: Boolean = false,
        /** The pictures of the slot's copies that have come in so far, by commit. */
        val pictures: Map<String, ImageBitmap> = emptyMap(),
        val copies: List<SavedCopy> = emptyList(),
        /** Whether the newest copy is the save on this device. */
        val isCurrent: Boolean = false,
        val hasMore: Boolean = false,
        val isLoading: Boolean = true,
        val isRestoring: Boolean = false,
        /** Why there is nothing to show, or no more of it. */
        val problem: GitHubProblem? = null,
    )

    sealed class Outcome {
        data class Restored(val game: Game, val slot: Int?, val isSent: Boolean) : Outcome()

        data class Failed(val problem: GitHubProblem) : Outcome()
    }

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    private val _outcomes = Channel<Outcome>(Channel.BUFFERED)
    val outcomes = _outcomes.receiveAsFlow()

    private var page = 1
    private var loading: Job? = null

    init {
        loading =
            viewModelScope.launch {
                val game = retrogradeDb.gameDao().selectById(gameId)
                val hasSlots = game != null && hasStates(game) && includesStates()
                _state.update { it.copy(game = game, hasSlots = hasSlots) }
                load(1)
            }
    }

    private suspend fun includesStates() = withContext(Dispatchers.IO) { gitHubSaveSync.settings.read().includeStates }

    private fun hasStates(game: Game) =
        runCatching { GameSystem.findById(game.systemId).systemCoreConfigs.any { it.statesSupported } }
            .getOrDefault(false)

    fun show(slot: Int?) {
        val current = _state.value
        if (current.slot == slot || current.isRestoring || current.game == null) return

        _state.update {
            it.copy(slot = slot, copies = emptyList(), pictures = emptyMap(), isCurrent = false, hasMore = false)
        }
        startLoading(1)
    }

    fun retry() = startLoading(page)

    fun loadMore() = startLoading(page + 1)

    /** Whatever was still coming in is for something no longer shown. */
    private fun startLoading(wanted: Int) {
        loading?.cancel()
        loading = viewModelScope.launch { load(wanted) }
    }

    fun restore(copy: SavedCopy) {
        val game = _state.value.game ?: return
        val slot = _state.value.slot
        if (_state.value.isRestoring) return

        loading?.cancel()
        viewModelScope.launch {
            _state.update { it.copy(isRestoring = true) }
            gitHubSaveSync.restore(game, slot, copy)
                .onSuccess {
                    _outcomes.send(Outcome.Restored(game, slot, isSent = it))
                }
                .onFailure { _outcomes.send(Outcome.Failed(it.gitHubProblem())) }
            _state.update { it.copy(isRestoring = false) }
            startLoading(1)
        }
    }

    private suspend fun load(wanted: Int) {
        val game = _state.value.game ?: return
        val slot = _state.value.slot
        _state.update { it.copy(isLoading = true, problem = null) }
        gitHubSaveSync.history(game, slot, wanted)
            .onSuccess { history ->
                page = wanted
                _state.update {
                    it.copy(
                        copies = if (wanted == 1) history.copies else it.copies + history.copies,
                        isCurrent = if (wanted == 1) history.isCurrent else it.isCurrent,
                        hasMore = history.hasMore,
                        isLoading = false,
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(isLoading = false, problem = e.gitHubProblem()) } }

        if (slot != null) loadPictures(game, slot)
    }

    /** One by one, since the list is of use without them. */
    private suspend fun loadPictures(
        game: Game,
        slot: Int,
    ) {
        _state.value.copies.filter { it.commit !in _state.value.pictures }.forEach { copy ->
            val bytes = gitHubSaveSync.picture(game, slot, copy) ?: return@forEach
            val picture =
                withContext(Dispatchers.Default) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } ?: return@forEach
            _state.update { it.copy(pictures = it.pictures + (copy.commit to picture)) }
        }
    }
}
