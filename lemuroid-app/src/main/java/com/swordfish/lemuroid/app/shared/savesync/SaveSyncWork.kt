package com.swordfish.lemuroid.app.shared.savesync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.shared.NotificationsManager
import com.swordfish.lemuroid.app.utils.android.createSyncForegroundInfo
import com.swordfish.lemuroid.lib.injection.AndroidWorkerInjection
import com.swordfish.lemuroid.lib.injection.WorkerKey
import com.swordfish.lemuroid.lib.library.findByName
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.savesync.github.GitHubProblem
import com.swordfish.lemuroid.lib.savesync.github.GitHubSaveSync
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncSettings
import com.swordfish.lemuroid.lib.savesync.github.SaveSyncChoice
import dagger.Binds
import dagger.android.AndroidInjector
import dagger.multibindings.IntoMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class SaveSyncWork(context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {
    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var gitHubSaveSync: GitHubSaveSync

    @Inject
    lateinit var settingsManager: SettingsManager

    override suspend fun doWork(): Result {
        AndroidWorkerInjection.inject(this)

        return when (gitHubSaveSync.choice()) {
            SaveSyncChoice.GITHUB -> syncWithGitHub()
            SaveSyncChoice.ACCOUNT -> syncWithAccount()
            SaveSyncChoice.OFF -> Result.success()
        }
    }

    private suspend fun syncWithGitHub(): Result {
        val isAutoSync = inputData.getBoolean(IS_AUTO, false)
        val state = gitHubSaveSync.settings.read()
        if (!state.isConfigured || (isAutoSync && !state.automatic)) {
            return Result.success()
        }

        // The game's process ends a moment after the game does, and until then nothing can be received.
        if (inputData.getBoolean(IS_AFTER_GAME, false)) delay(GAME_CLOSING_MILLIS)

        // Only for one that was asked for. An automatic one takes seconds, after every game.
        if (!isAutoSync) displayNotification()

        val problem = gitHubSaveSync.sync()
        return if (isAutoSync && problem == GitHubProblem.OFFLINE) Result.retry() else Result.success()
    }

    private suspend fun syncWithAccount(): Result {
        if (!shouldPerformSaveSync()) {
            return Result.success()
        }

        displayNotification()

        val coresToSync =
            settingsManager.syncStatesCores()
                .mapNotNull { findByName(it) }
                .toSet()

        try {
            saveSyncManager.sync(coresToSync)
        } catch (e: Throwable) {
            Timber.e(e, "Error in saves sync")
        }

        return Result.success()
    }

    private suspend fun shouldPerformSaveSync(): Boolean {
        val conditionsToRunThisWork =
            flow {
                emit(saveSyncManager.isSupported())
                emit(saveSyncManager.isConfigured())
                emit(settingsManager.syncSaves())
                emit(shouldScheduleThisSync())
            }

        return conditionsToRunThisWork.firstOrNull { !it } ?: true
    }

    private suspend fun shouldScheduleThisSync(): Boolean {
        val isAutoSync = inputData.getBoolean(IS_AUTO, false)
        val isManualSync = !isAutoSync
        return settingsManager.autoSaveSync() && isAutoSync || isManualSync
    }

    private fun displayNotification() {
        setForegroundAsync(foregroundInfo())
    }

    /** Asked for by Android 11 and older, where work that starts at once needs a notification. */
    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo()

    private fun foregroundInfo(): ForegroundInfo =
        createSyncForegroundInfo(
            NotificationsManager.SAVE_SYNC_NOTIFICATION_ID,
            NotificationsManager(applicationContext).saveSyncNotification(),
        )

    companion object {
        val UNIQUE_WORK_ID: String = SaveSyncWork::class.java.simpleName
        val UNIQUE_PERIODIC_WORK_ID: String = SaveSyncWork::class.java.simpleName + "Periodic"
        val UNIQUE_AFTER_GAME_WORK_ID: String = SaveSyncWork::class.java.simpleName + "AfterGame"
        private const val IS_AUTO = "IS_AUTO"
        private const val IS_AFTER_GAME = "IS_AFTER_GAME"
        private const val GAME_CLOSING_MILLIS = 2000L

        fun enqueueManualWork(applicationContext: Context) {
            val inputData: Data = workDataOf(IS_AUTO to false)

            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_ID,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SaveSyncWork>()
                    .setInputData(inputData)
                    .build(),
            )
        }

        fun enqueueAutoWork(
            applicationContext: Context,
            afterGame: Boolean = false,
        ) {
            val inputData: Data = workDataOf(IS_AUTO to true)
            val isGitHub = GitHubSyncSettings(applicationContext).chosen() == SaveSyncChoice.GITHUB

            // Slightly late after a game, because maybe the user wants to play another.
            val delayMinutes =
                when {
                    !afterGame -> 0L
                    isGitHub -> 1L
                    else -> 5L
                }

            WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_ID,
                ExistingPeriodicWorkPolicy.REPLACE,
                PeriodicWorkRequestBuilder<SaveSyncWork>(3, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(if (isGitHub) NetworkType.CONNECTED else NetworkType.UNMETERED)
                            .setRequiresBatteryNotLow(!isGitHub)
                            .build(),
                    )
                    .setInputData(inputData)
                    .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                    .build(),
            )
        }

        /**
         * Sends what the game just saved, at once. The periodic work is no use for it: Android may
         * hold that back for hours once the screen is off.
         */
        fun enqueueAfterGameWork(applicationContext: Context) {
            if (GitHubSyncSettings(applicationContext).chosen() != SaveSyncChoice.GITHUB) return

            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                UNIQUE_AFTER_GAME_WORK_ID,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SaveSyncWork>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInputData(workDataOf(IS_AUTO to true, IS_AFTER_GAME to true))
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build(),
            )
        }

        fun cancelAfterGameWork(applicationContext: Context) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(UNIQUE_AFTER_GAME_WORK_ID)
        }

        fun cancelManualWork(applicationContext: Context) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(UNIQUE_WORK_ID)
        }

        fun cancelAutoWork(applicationContext: Context) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(UNIQUE_PERIODIC_WORK_ID)
        }
    }

    @dagger.Module(subcomponents = [Subcomponent::class])
    abstract class Module {
        @Binds
        @IntoMap
        @WorkerKey(SaveSyncWork::class)
        abstract fun bindMyWorkerFactory(builder: Subcomponent.Builder): AndroidInjector.Factory<out ListenableWorker>
    }

    @dagger.Subcomponent
    interface Subcomponent : AndroidInjector<SaveSyncWork> {
        @dagger.Subcomponent.Builder
        abstract class Builder : AndroidInjector.Builder<SaveSyncWork>()
    }
}
