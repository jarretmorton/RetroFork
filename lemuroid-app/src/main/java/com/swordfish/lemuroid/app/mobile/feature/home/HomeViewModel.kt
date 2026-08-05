package com.swordfish.lemuroid.app.mobile.feature.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.settings.StorageAccessLauncher
import com.swordfish.lemuroid.app.shared.settings.StorageFrameworkPickerLauncher
import com.swordfish.lemuroid.common.coroutines.combine
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.metaSystemID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class HomeViewModel(
    appContext: Context,
    retrogradeDb: RetrogradeDatabase,
    private val coresSelection: CoresSelection,
) : ViewModel() {
    companion object {
        const val CAROUSEL_MAX_ITEMS = 10
        const val DEBOUNCE_TIME = 100L
    }

    class Factory(
        val appContext: Context,
        val retrogradeDb: RetrogradeDatabase,
        val coresSelection: CoresSelection,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(appContext, retrogradeDb, coresSelection) as T
        }
    }

    /**
     * One carousel per system, in place of the Systems tab.
     *
     * Uncapped, unlike the Favorites and Recent shelves above it. Those two are summaries and the
     * full set is always a row further down; these rows *are* the library, so a limit would put
     * most of a collection out of reach of anything but search.
     */
    data class SystemRow(
        val id: String,
        val title: String,
        val bits: Int,
        val releaseYear: Int,
        val games: List<Game>,
    )

    data class UIState(
        val favoritesGames: List<Game> = emptyList(),
        val recentGames: List<Game> = emptyList(),
        val systemRows: List<SystemRow> = emptyList(),
        val indexInProgress: Boolean = true,
        val showNoNotificationPermissionCard: Boolean = false,
        val showNoMicrophonePermissionCard: Boolean = false,
        val showNoGamesCard: Boolean = false,
        val showDesmumeDeprecatedCard: Boolean = false,
        val showNoStorageAccessCard: Boolean = false,
    )

    /**
     * Notifications and All Files access travel together so the combine below keeps its arity;
     * its `combine` overload only goes so wide.
     */
    private data class PermissionsState(
        val notificationsEnabled: Boolean = true,
        val storageAccessGranted: Boolean = true,
    )

    private val microphonePermissionEnabledState = MutableStateFlow(true)
    private val permissionsState = MutableStateFlow(PermissionsState())
    private val uiStates = MutableStateFlow(UIState())

    fun getViewStates(): Flow<UIState> {
        return uiStates
    }

    fun changeLocalStorageFolder(context: Context) {
        StorageFrameworkPickerLauncher.pickFolder(context)
    }

    fun updatePermissions(context: Context) {
        permissionsState.value =
            PermissionsState(
                notificationsEnabled = isNotificationsPermissionGranted(context),
                storageAccessGranted = DirectoriesManager(context).hasVisibleStorageAccess(),
            )
        microphonePermissionEnabledState.value = isMicrophonePermissionGranted(context)
    }

    /** Sends the user to the system screen that grants All Files access. */
    fun requestStorageAccess(context: Context) {
        StorageAccessLauncher.requestAllFilesAccess(context)
    }

    private fun isNotificationsPermissionGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }

        val permissionResult =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            )

        return permissionResult == PackageManager.PERMISSION_GRANTED
    }

    private fun isMicrophonePermissionGranted(context: Context): Boolean {
        val permissionResult =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            )

        return permissionResult == PackageManager.PERMISSION_GRANTED
    }

    private fun buildViewState(
        favoritesGames: List<Game>,
        recentGames: List<Game>,
        systemRows: List<SystemRow>,
        indexInProgress: Boolean,
        permissions: PermissionsState,
        showMicrophoneCard: Boolean,
        showDesmumeWarning: Boolean,
    ): UIState {
        // Every game belongs to a system, so no rows means no games — a stronger test than the
        // three-way check this replaced, which could only ever have been true at the same time.
        val noGames = systemRows.isEmpty()

        return UIState(
            favoritesGames = favoritesGames,
            recentGames = recentGames,
            systemRows = systemRows,
            indexInProgress = indexInProgress,
            showNoNotificationPermissionCard = !permissions.notificationsEnabled,
            showNoMicrophonePermissionCard = showMicrophoneCard,
            showNoGamesCard = noGames,
            showDesmumeDeprecatedCard = showDesmumeWarning,
            showNoStorageAccessCard = !permissions.storageAccessGranted,
        )
    }

    init {
        viewModelScope.launch {
            val uiStatesFlow =
                combine(
                    favoritesGames(retrogradeDb),
                    recentGames(retrogradeDb),
                    systemRows(retrogradeDb, appContext),
                    indexingInProgress(appContext),
                    permissionsState,
                    microphoneNotification(retrogradeDb),
                    desmumeWarningNotification(),
                    ::buildViewState,
                )

            uiStatesFlow
                .debounce(DEBOUNCE_TIME)
                .flowOn(Dispatchers.IO)
                .collect { uiStates.value = it }
        }
    }

    private fun indexingInProgress(appContext: Context) =
        PendingOperationsMonitor(appContext).anyLibraryOperationInProgress()

    /**
     * By generation: the 8-bits, then the 16-bits, then the 32s and the 64s, and oldest first
     * inside each. Favorites and Recents above already answer "what do I want right now", which
     * frees these rows to be ordered by something other than convenience.
     *
     * Note this is not the same as pure chronology — the Nintendo 64 lands *after* the DS and the
     * PSP, both of which are 32-bit machines that came out later. That is inherent in sorting by
     * bit width and is the point of doing it.
     *
     * Title is the last tie-break, not for any editorial reason but so that two systems of the same
     * generation and year — the DS and the PSP, both 2004 — cannot swap places between two reads of
     * the same data.
     */
    private fun systemRows(
        retrogradeDb: RetrogradeDatabase,
        appContext: Context,
    ): Flow<List<SystemRow>> =
        retrogradeDb.gameDao()
            .selectAllAsFlow()
            .map { games ->
                games
                    .groupBy { GameSystem.findById(it.systemId).metaSystemID() }
                    .map { (metaSystem, systemGames) ->
                        SystemRow(
                            id = metaSystem.name,
                            title = appContext.getString(metaSystem.titleResId),
                            bits = metaSystem.bits,
                            releaseYear = metaSystem.releaseYear,
                            games = systemGames,
                        )
                    }
                    .sortedWith(compareBy({ it.bits }, { it.releaseYear }, { it.title }))
            }

    private fun recentGames(retrogradeDb: RetrogradeDatabase) =
        retrogradeDb.gameDao().selectFirstUnfavoriteRecents(CAROUSEL_MAX_ITEMS)

    private fun favoritesGames(retrogradeDb: RetrogradeDatabase) =
        retrogradeDb.gameDao().selectFirstFavorites(CAROUSEL_MAX_ITEMS)

    private fun dsGamesCount(retrogradeDb: RetrogradeDatabase): Flow<Int> {
        return retrogradeDb.gameDao().selectSystemsWithCount()
            .map { systems ->
                systems
                    .firstOrNull { it.systemId == SystemID.NDS.dbname }
                    ?.count
                    ?: 0
            }
            .distinctUntilChanged()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun microphoneNotification(db: RetrogradeDatabase): Flow<Boolean> {
        return microphonePermissionEnabledState
            .flatMapLatest { isMicrophoneEnabled ->
                if (isMicrophoneEnabled) {
                    flowOf(false)
                } else {
                    combine(
                        coresSelection.getSelectedCores(),
                        dsGamesCount(db),
                    ) { cores, dsCount ->
                        cores.any { it.coreConfig.supportsMicrophone } &&
                            dsCount > 0
                    }
                }
                    .distinctUntilChanged()
            }
    }

    private fun desmumeWarningNotification(): Flow<Boolean> {
        return coresSelection.getSelectedCores()
            .map { cores -> cores.any { it.coreConfig.coreID == CoreID.DESMUME } }
            .distinctUntilChanged()
    }
}
