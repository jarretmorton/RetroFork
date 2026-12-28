package com.swordfish.lemuroid.app.mobile.feature.savehistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.gitHubProblem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.savesync.github.GitHubProblem
import com.swordfish.lemuroid.lib.savesync.github.GitHubSaveSync
import com.swordfish.lemuroid.lib.savesync.github.SavedCopy
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
        val copies: List<SavedCopy> = emptyList(),
        /** Whether the newest copy is the save on this device. */
        val isCurrent: Boolean = false,
        val hasMore: Boolean = false,
        val isLoading: Boolean = true,
        /** Restoring or deleting. */
        val isWorking: Boolean = false,
        /** Why there is nothing to show, or no more of it. */
        val problem: GitHubProblem? = null,
    )

    sealed class Outcome {
        data class Restored(val game: Game, val isSent: Boolean) : Outcome()

        data class NotRestored(val problem: GitHubProblem) : Outcome()

        object Deleted : Outcome()

        data class NotDeleted(val problem: GitHubProblem) : Outcome()
    }

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    private val _outcomes = Channel<Outcome>(Channel.BUFFERED)
    val outcomes = _outcomes.receiveAsFlow()

    private var page = 1

    init {
        viewModelScope.launch {
            val game = retrogradeDb.gameDao().selectById(gameId)
            _state.update { it.copy(game = game) }
            load(1)
        }
    }

    fun retry() {
        viewModelScope.launch { load(page) }
    }

    fun loadMore() {
        viewModelScope.launch { load(page + 1) }
    }

    fun restore(copy: SavedCopy) {
        val game = _state.value.game ?: return
        if (_state.value.isWorking) return

        viewModelScope.launch {
            _state.update { it.copy(isWorking = true) }
            gitHubSaveSync.restore(game, copy)
                .onSuccess {
                    _outcomes.send(Outcome.Restored(game, isSent = it))
                    load(1)
                }
                .onFailure { _outcomes.send(Outcome.NotRestored(it.gitHubProblem())) }
            _state.update { it.copy(isWorking = false) }
        }
    }

    fun delete(copy: SavedCopy) {
        val game = _state.value.game ?: return
        if (_state.value.isWorking) return

        viewModelScope.launch {
            _state.update { it.copy(isWorking = true) }
            gitHubSaveSync.delete(game, copy)
                .onSuccess {
                    _state.update { it.copy(copies = it.copies - copy) }
                    _outcomes.send(Outcome.Deleted)
                }
                .onFailure { _outcomes.send(Outcome.NotDeleted(it.gitHubProblem())) }
            _state.update { it.copy(isWorking = false) }
        }
    }

    private suspend fun load(wanted: Int) {
        val game = _state.value.game ?: return
        _state.update { it.copy(isLoading = true, problem = null) }
        gitHubSaveSync.history(game, wanted)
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
    }
}
