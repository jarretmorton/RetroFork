package com.swordfish.lemuroid.ext.feature.savesync

import android.app.Activity
import android.content.Context
import com.swordfish.lemuroid.ext.R
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat

/**
 * OneDrive save sync.
 *
 * The differ is a direct port of the play flavour's Google Drive implementation — same
 * local-only / remote-only / both-updated shape, same "newest wins" rule. Only the I/O changed:
 * Graph over OkHttp instead of the Drive SDK, and a real mirrored folder tree instead of Drive's
 * hidden appDataFolder, so the OneDrive copy is browsable and matches what the Files app shows
 * locally.
 */
class SaveSyncManagerImpl(
    private val appContext: Context,
    private val directoriesManager: DirectoriesManager,
) : SaveSyncManager() {
    private val preferences by lazy { SharedPreferencesHelper.getSharedPreferences(appContext) }

    private val auth by lazy { OneDriveAuthFactory.create(appContext) }

    private val graph by lazy { GraphClient(OneDriveAuthFactory.httpClient(), auth) }

    /**
     * Files replaced during the sync currently running.
     *
     * "Newest wins" is the right rule, but silently discarding the other copy is not: the losing
     * side may have been a real play session. Guarded by `SYNC_LOCK` along with the sync itself.
     */
    private val overwritten = mutableListOf<String>()

    override fun getProvider(): String = "OneDrive"

    override fun getSettingsActivity(): Class<out Activity> = ActivateOneDriveActivity::class.java

    override fun isSupported(): Boolean = auth.isConfigured()

    override fun isConfigured(): Boolean = auth.isConfigured() && auth.isSignedIn()

    override fun configurationKeys(): Set<String> = OneDriveAuth.CONFIGURATION_KEYS

    override fun getLastSyncInfo(): String {
        val timestamp = preferences.getLong(PREF_LAST_SYNC, 0L)
        val dateString =
            if (timestamp > 0) {
                SimpleDateFormat.getDateTimeInstance().format(timestamp)
            } else {
                "-"
            }
        val summary = appContext.getString(R.string.onedrive_last_sync_completed, dateString)
        val replaced = preferences.getString(PREF_LAST_SYNC_OVERWRITES, null)

        return if (replaced.isNullOrEmpty()) summary else "$summary\n$replaced"
    }

    override fun getConfigInfo(): String {
        if (!auth.isConfigured()) {
            return appContext.getString(R.string.onedrive_not_available)
        }
        val account = auth.accountName()
        return if (account != null) {
            appContext.getString(R.string.onedrive_connected_summary, account)
        } else {
            appContext.getString(R.string.onedrive_connected_none_summary)
        }
    }

    override suspend fun sync(cores: Set<CoreID>): Unit =
        withContext(Dispatchers.IO) {
            synchronized(SYNC_LOCK) {
                runCatching { performSync(cores) }
                    .onFailure { Timber.e(it, "Error while performing save sync.") }
            }
        }

    private fun performSync(cores: Set<CoreID>) {
        if (!isConfigured()) {
            Timber.i("Skipping sync: OneDrive is not configured")
            return
        }

        Timber.i("Starting OneDrive sync")
        overwritten.clear()

        syncFolder(SAVES_FOLDER, directoriesManager.getSavesDirectory(), null)

        if (cores.isNotEmpty()) {
            // States are keyed by system id, so a core selection has to be widened to every
            // system that core serves — mgba covers both GB and GBA, for instance.
            val systemIds = cores.flatMap { systemIdsForCore(it) }.toSet()
            syncFolder(STATES_FOLDER, directoriesManager.getStatesDirectory(), systemIds)
        }

        // Per-game remaps and viewport overrides (Phases 3-4) ride along with the saves.
        syncFolder(CONFIGS_FOLDER, directoriesManager.getConfigsDirectory(), null)

        preferences.edit()
            .putLong(PREF_LAST_SYNC, System.currentTimeMillis())
            .putString(PREF_LAST_SYNC_OVERWRITES, describeOverwrites())
            .apply()
        Timber.i("OneDrive sync finished")
    }

    /**
     * What was replaced, short enough to sit under a settings row.
     *
     * Names the files rather than only counting them: "1 file replaced" is not actionable, and the
     * whole point is being able to tell whether the copy that lost was one you cared about.
     */
    private fun describeOverwrites(): String {
        if (overwritten.isEmpty()) return ""

        val shown = overwritten.take(MAX_REPORTED_OVERWRITES)
        val remainder = overwritten.size - shown.size

        val names = shown.joinToString(", ")
        return if (remainder > 0) {
            appContext.getString(R.string.onedrive_last_sync_replaced_more, names, remainder)
        } else {
            appContext.getString(R.string.onedrive_last_sync_replaced, names)
        }
    }

    /**
     * @param systemIds when non-null, only files under these top-level directories are synced.
     */
    private fun syncFolder(
        folderName: String,
        localFolder: File,
        systemIds: Set<String>?,
    ) {
        val remotePath = "$REMOTE_ROOT/$folderName"

        val remoteFiles =
            graph.listFiles(remotePath).associateBy { it.relativePath }
        val localFiles = buildLocalFileMap(localFolder)

        val keys = SyncPlanner.filterKeys(remoteFiles.keys + localFiles.keys, systemIds)
        Timber.i(
            "Syncing %s: %d remote, %d local, %d to consider",
            folderName,
            remoteFiles.size,
            localFiles.size,
            keys.size,
        )

        keys.forEach { key ->
            runCatching {
                handleFilePair(remotePath, localFolder, key, remoteFiles[key], localFiles[key])
            }.onFailure {
                // One bad file must not abandon the rest of the sync.
                Timber.w(it, "Could not sync %s", key)
            }
        }
    }

    private fun handleFilePair(
        remoteFolderPath: String,
        localFolder: File,
        relativePath: String,
        remoteFile: GraphClient.RemoteFile?,
        localFile: File?,
    ) {
        val remotePath = "$remoteFolderPath/$relativePath"
        val action = SyncPlanner.decide(remoteFile?.lastModified, localFile?.lastModified())

        Timber.i("%s -> %s", relativePath, action)

        when (action) {
            SyncPlanner.Action.DOWNLOAD_NEW ->
                downloadToLocal(remotePath, File(localFolder, relativePath), remoteFile!!.lastModified)

            SyncPlanner.Action.DOWNLOAD_UPDATED -> {
                // Both sides had this file and the remote one was newer, so the local copy is
                // about to disappear. Say which way it went — "replaced" alone leaves you unable
                // to tell a lost play session from a routine catch-up.
                noteOverwrite(relativePath, R.string.onedrive_replaced_local)
                downloadToLocal(remotePath, localFile!!, remoteFile!!.lastModified)
            }

            SyncPlanner.Action.UPLOAD_NEW -> graph.upload(remotePath, localFile!!)

            SyncPlanner.Action.UPLOAD_UPDATED -> {
                noteOverwrite(relativePath, R.string.onedrive_replaced_remote)
                graph.upload(remotePath, localFile!!)
            }

            SyncPlanner.Action.NOTHING -> Unit
        }
    }

    private fun noteOverwrite(
        relativePath: String,
        sideResId: Int,
    ) {
        val side = appContext.getString(sideResId)
        Timber.w("Replacing the %s copy of %s", side, relativePath)
        overwritten += appContext.getString(R.string.onedrive_replaced_entry, relativePath, side)
    }

    private fun downloadToLocal(
        remotePath: String,
        destination: File,
        lastModified: Long,
    ) {
        graph.download(remotePath, destination)
        // Carry the timestamp across, otherwise the file looks locally-modified next time and
        // would be uploaded straight back.
        if (lastModified > 0) {
            destination.setLastModified(lastModified)
        }
    }

    private fun buildLocalFileMap(folder: File): Map<String, File> {
        if (!folder.isDirectory) return emptyMap()
        return folder.walkBottomUp()
            .filter { it.isFile && it.length() > 0 }
            .associateBy { it.toRelativeString(folder).replace(File.separatorChar, '/') }
    }

    override fun computeSavesSpace(): String = getSizeHumanReadable(directoriesManager.getSavesDirectory())

    override fun computeStatesSpace(core: CoreID): String {
        // States moved from states/<coreName>/ to states/<systemId>/ in Phase 1, so a core's
        // usage is the sum over every system it serves.
        val size =
            systemIdsForCore(core)
                .map { directoriesManager.getStatesDirectory(it) }
                .sumOf { directorySize(it) }
        return android.text.format.Formatter.formatShortFileSize(appContext, size)
    }

    private fun systemIdsForCore(coreID: CoreID): List<String> =
        runCatching { GameSystem.findSystemForCore(coreID).map { it.id.dbname } }
            .getOrDefault(emptyList())

    private fun getSizeHumanReadable(directory: File): String =
        android.text.format.Formatter.formatShortFileSize(appContext, directorySize(directory))

    private fun directorySize(directory: File): Long =
        if (!directory.isDirectory) {
            0L
        } else {
            directory.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        }

    companion object {
        /** Mirrors the local tree so the OneDrive copy is browsable and recognisable. */
        const val REMOTE_ROOT = "Emulation"
        const val SAVES_FOLDER = "saves"
        const val STATES_FOLDER = "states"
        const val CONFIGS_FOLDER = "configs"

        private const val PREF_LAST_SYNC = "retrofork_onedrive_last_sync"
        private const val PREF_LAST_SYNC_OVERWRITES = "retrofork_onedrive_last_sync_overwrites"

        /** Enough to recognise what happened without turning a settings row into a wall of text. */
        private const val MAX_REPORTED_OVERWRITES = 3
        private val SYNC_LOCK = Object()
    }
}
