package com.swordfish.lemuroid.app.mobile.feature.settings.savesync

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SaveSyncSettingsViewModel(
    private val application: Application,
    private val saveSyncManager: SaveSyncManager,
) : ViewModel() {
    class Factory(
        private val application: Application,
        private val saveSyncManager: SaveSyncManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SaveSyncSettingsViewModel(application, saveSyncManager) as T
        }
    }

    val saveSyncInProgress = PendingOperationsMonitor(getContext()).anySaveOperationInProgress()

    data class State(
        val isConfigured: Boolean = false,
        val configInfo: String = "",
        val savesSpace: String = "",
        val lastSyncInfo: String = "",
        val coreNames: List<String> = emptyList(),
        val coreVisibleNames: List<String> = emptyList(),
        val provider: String = "",
        val settingsActivity: Class<out Activity>? = null,
    )

    /**
     * Bumped to rebuild the state. Upstream emitted once, which was fine when sign-in recreated
     * the screen — but RetroFork's OneDrive sign-in returns to a still-composed screen, which
     * would go on claiming "tap to connect" after a successful connection.
     */
    private val refreshTrigger = MutableStateFlow(0)

    private val preferences by lazy { SharedPreferencesHelper.getSharedPreferences(getContext()) }

    /**
     * Rebuilds the state the moment the tokens land, not just when the screen is resumed.
     *
     * Resume alone was not enough, and the reason is a race in the sign-in activity: the redirect
     * arrives, `completeAuthorization` starts the token exchange on a scope of its own, and the
     * very next `onResume` sees "the browser was shown and we are back" and finishes. So this
     * screen resumed — and refreshed — while the exchange was still in flight, read
     * `isConfigured() == false`, and left every sub-option greyed out until the user navigated
     * away and back. The success toast arriving a moment later made that look like a bug in the
     * connection rather than in when we looked.
     *
     * Watching the preferences instead means the state follows the thing it describes, whenever
     * that changes and from whichever process changed it.
     */
    private val configurationListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in saveSyncManager.configurationKeys()) {
                refresh()
            }
        }

    val uiState =
        refreshTrigger
            .map { buildState() }
            .flowOn(Dispatchers.IO)
            .stateIn(
                viewModelScope,
                SharingStarted.Lazily,
                State(),
            )

    init {
        preferences.registerOnSharedPreferenceChangeListener(configurationListener)
    }

    override fun onCleared() {
        preferences.unregisterOnSharedPreferenceChangeListener(configurationListener)
        super.onCleared()
    }

    /** Call when the screen becomes visible again, e.g. on returning from sign-in. */
    fun refresh() {
        refreshTrigger.value += 1
    }

    private fun buildState(): State {
        return State(
            saveSyncManager.isConfigured(),
            saveSyncManager.getConfigInfo(),
            saveSyncManager.computeSavesSpace(),
            saveSyncManager.getLastSyncInfo(),
            computeCoreNames(),
            computeCoreVisibleNames(),
            saveSyncManager.getProvider(),
            saveSyncManager.getSettingsActivity(),
        )
    }

    /**
     * Only cores some system actually runs on.
     *
     * DeSmuME is still in [CoreID] because it can still read a save left behind by it, but nothing
     * launches with it any more — and a core belonging to no system produces a row labelled with
     * an empty system list, which reads as a blank line with a file size after it.
     */
    private fun syncableCores(): List<CoreID> = CoreID.values().filter { GameSystem.findSystemForCore(it).isNotEmpty() }

    private fun computeCoreNames(): List<String> {
        return syncableCores().map { it.coreName }
    }

    private fun computeCoreVisibleNames(): List<String> {
        val context = getContext()
        return syncableCores().map { saveSyncManager.getDisplayNameForCore(context, it) }
    }

    private fun getContext(): Context {
        return application.applicationContext
    }
}
