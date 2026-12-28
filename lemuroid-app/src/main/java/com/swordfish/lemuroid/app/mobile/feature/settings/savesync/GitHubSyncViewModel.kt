package com.swordfish.lemuroid.app.mobile.feature.settings.savesync

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.savesync.SaveSyncWork
import com.swordfish.lemuroid.lib.savesync.github.GitHubException
import com.swordfish.lemuroid.lib.savesync.github.GitHubProblem
import com.swordfish.lemuroid.lib.savesync.github.GitHubSaveSync
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncSettings
import com.swordfish.lemuroid.lib.savesync.github.SaveSyncChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GitHubSyncViewModel(
    private val application: Application,
    private val gitHubSaveSync: GitHubSaveSync,
) : ViewModel() {
    class Factory(
        private val application: Application,
        private val gitHubSaveSync: GitHubSaveSync,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            GitHubSyncViewModel(application, gitHubSaveSync) as T
    }

    data class State(
        val choice: SaveSyncChoice,
        val settings: GitHubSyncSettings.State = GitHubSyncSettings.State(),
        val isSyncing: Boolean = false,
    )

    /** What is typed, which is not in use until it is saved. */
    data class Form(
        val repository: String = "",
        val branch: String = "",
        val token: String = "",
        val tokenExpires: Long? = null,
        val device: String = "",
    )

    data class Message(val text: String, val isError: Boolean = false)

    private val settings = gitHubSaveSync.settings

    /** Null until it is read. */
    val state =
        combine(
            settings.states(),
            PendingOperationsMonitor(application).anySaveOperationInProgress(),
        ) { settings, isSyncing -> State(gitHubSaveSync.choice(settings), settings, isSyncing) }
            .stateIn(viewModelScope, SharingStarted.Lazily, null)

    // In memory only: a token must not end up in a saved instance state.
    var form by mutableStateOf(Form())

    var message by mutableStateOf<Message?>(null)
        private set

    var isTesting by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch { form = withContext(Dispatchers.IO) { readForm() } }
    }

    fun choose(choice: SaveSyncChoice) {
        settings.choose(choice)
        SaveSyncWork.cancelManualWork(application)
        SaveSyncWork.cancelAfterGameWork(application)
        SaveSyncWork.enqueueAutoWork(application)
    }

    fun setAutomatic(automatic: Boolean) = settings.setAutomatic(automatic)

    fun setIncludeStates(include: Boolean) = settings.setIncludeStates(include)

    fun syncNow() = SaveSyncWork.enqueueManualWork(application)

    fun save() {
        val repository = checkedRepository() ?: return
        val token = form.token.trim()
        viewModelScope.launch {
            val saved =
                withContext(Dispatchers.IO) {
                    runCatching { settings.save(detailsOf(repository), token) }.map { readForm() }
                }
            form = saved.getOrElse { return@launch show(R.string.github_sync_token_not_saved, isError = true) }

            if (token.isEmpty()) {
                show(R.string.github_sync_saved_without_token)
            } else {
                show(R.string.github_sync_saved)
                SaveSyncWork.enqueueAutoWork(application)
            }
        }
    }

    fun testConnection() {
        val repository = checkedRepository() ?: return
        val token = form.token.trim()
        if (token.isEmpty()) return show(R.string.github_sync_no_token, isError = true)

        val connection = GitHubSyncSettings.connection(detailsOf(repository), token) ?: return
        viewModelScope.launch {
            isTesting = true
            message = Message(application.getString(R.string.github_sync_testing))
            gitHubSaveSync.test(connection)
                .onSuccess {
                    message =
                        Message(
                            application.resources.getQuantityString(
                                R.plurals.github_sync_test_worked,
                                it.saves,
                                it.fullName,
                                it.branch,
                                it.saves,
                            ),
                        )
                }
                .onFailure { show(problemText(it.gitHubProblem()), isError = true) }
            isTesting = false
        }
    }

    fun forgetToken() {
        form = form.copy(token = "", tokenExpires = null)
        settings.forgetToken()
        show(R.string.github_sync_token_forgotten)
    }

    fun disconnect() {
        SaveSyncWork.cancelManualWork(application)
        SaveSyncWork.cancelAfterGameWork(application)
        SaveSyncWork.cancelAutoWork(application)
        settings.disconnect()
        form = Form(device = defaultDevice())
        show(R.string.github_sync_disconnected)
    }

    private fun readForm(): Form {
        val details = settings.read().details
        return Form(
            repository = details.repository,
            branch = details.branch,
            token = settings.token().orEmpty(),
            tokenExpires = details.tokenExpires,
            device = details.device.ifEmpty { defaultDevice() },
        )
    }

    private fun detailsOf(repository: String) =
        GitHubSyncSettings.Details(
            repository = repository,
            branch = form.branch.trim().ifEmpty { GitHubSyncSettings.DEFAULT_BRANCH },
            tokenExpires = form.tokenExpires,
            device = form.device.trim().ifEmpty { defaultDevice() },
        )

    /** Null, and a message, if what is typed cannot work. */
    private fun checkedRepository(): String? {
        val repository = GitHubSyncSettings.parseRepository(form.repository)
        val token = form.token.trim()
        when {
            repository == null -> show(R.string.github_sync_bad_repository, isError = true)
            token.isNotEmpty() && !token.startsWith(TOKEN_PREFIX) ->
                show(R.string.github_sync_wrong_token_kind, isError = true)
            else -> return repository
        }
        return null
    }

    private fun defaultDevice() = application.getString(R.string.github_sync_default_device)

    private fun show(
        @StringRes text: Int,
        isError: Boolean = false,
    ) {
        message = Message(application.getString(text), isError)
    }
}

/** Only fine-grained tokens: any other kind reaches every repo the account has. */
internal const val TOKEN_PREFIX = "github_pat_"

fun Throwable.gitHubProblem(): GitHubProblem = (this as? GitHubException)?.problem ?: GitHubProblem.UNEXPECTED

/** What went wrong, and what to do about it. */
@StringRes
fun problemText(problem: GitHubProblem): Int =
    when (problem) {
        GitHubProblem.OFFLINE -> R.string.github_problem_offline
        GitHubProblem.BAD_TOKEN -> R.string.github_problem_bad_token
        GitHubProblem.NO_REPO -> R.string.github_problem_no_repo
        GitHubProblem.READ_ONLY_TOKEN -> R.string.github_problem_read_only_token
        GitHubProblem.PUBLIC_REPO -> R.string.github_problem_public_repo
        GitHubProblem.NO_BRANCH -> R.string.github_problem_no_branch
        GitHubProblem.EMPTY_REPO_OTHER_BRANCH -> R.string.github_problem_empty_repo_other_branch
        GitHubProblem.RATE_LIMITED -> R.string.github_problem_rate_limited
        GitHubProblem.BRANCH_MOVED -> R.string.github_problem_branch_moved
        GitHubProblem.GAME_OPEN -> R.string.github_problem_game_open
        GitHubProblem.UNEXPECTED -> R.string.github_problem_unexpected
    }
