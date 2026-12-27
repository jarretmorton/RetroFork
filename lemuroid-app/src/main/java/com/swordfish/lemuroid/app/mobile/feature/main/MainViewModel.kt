package com.swordfish.lemuroid.app.mobile.feature.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class MainViewModel(appContext: Context) : ViewModel() {
    class Factory(
        private val appContext: Context,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(appContext) as T
        }
    }

    data class UiState(
        val operationInProgress: Boolean = false,
        /** Whether saves are synced with GitHub, which keeps their history. */
        val hasSaveHistory: Boolean = false,
        /** When the GitHub token expires, if that is close enough to warn about. */
        val tokenExpires: Long? = null,
        val displaySearch: Boolean = false,
        val searchQuery: String = "",
    )

    private val currentRouteFlow = MutableStateFlow(MainRoute.HOME)
    private val gitHubFlow = GitHubSyncSettings(appContext).states()
    private val operationInProgressFlow = PendingOperationsMonitor(appContext).anyOperationInProgress()
    private val searchQueryFlow = MutableStateFlow("")

    val state = buildStateFlow()

    private fun buildStateFlow(): StateFlow<UiState> {
        val combinedFlows =
            combine(
                currentRouteFlow,
                gitHubFlow,
                operationInProgressFlow,
                searchQueryFlow,
            ) { currentRoute, gitHub, operationInProgress, searchQuery ->
                UiState(
                    operationInProgress = operationInProgress,
                    hasSaveHistory = gitHub.isInUse,
                    tokenExpires = gitHub.expiryToWarnAbout,
                    displaySearch = currentRoute == MainRoute.SEARCH,
                    searchQuery = searchQuery,
                )
            }

        return combinedFlows
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = UiState(),
            )
    }

    fun changeRoute(currentRoute: MainRoute) {
        currentRouteFlow.value = currentRoute
    }

    fun changeQueryString(newSearchQuery: String) {
        searchQueryFlow.value = newSearchQuery
    }
}
