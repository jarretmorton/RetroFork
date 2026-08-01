package com.swordfish.lemuroid.lib.storage

import android.content.Context
import android.os.Build
import android.os.Environment
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import java.io.File

/**
 * RetroFork keeps everything the user might want to see, back up or hand-edit in one visible
 * tree beside the ROMs, instead of buried in app-private storage:
 *
 * ```
 * Emulation/
 *   saves/<systemId>/Game.srm
 *   states/<systemId>/Game.state*
 *   configs/<systemId>/Game.remap.json
 *   logs/retrofork.log
 * ```
 *
 * Paths are raw [File]s, which is why the app asks for `MANAGE_EXTERNAL_STORAGE`. Without that
 * permission the identical tree is built inside the app's own external files directory instead,
 * so nothing breaks — the tree is simply invisible to the Files app until access is granted.
 *
 * Directories are keyed by Lemuroid's own **system id** (`Game.systemId`), not by core name, so
 * scanning, saves and states all agree on where a game's files live. One core can serve several
 * systems (mgba covers both GB and GBA), which is why core name is the wrong key.
 */
class DirectoriesManager(private val appContext: Context) {
    /**
     * Whether the visible tree on shared storage is actually writable. When this is false every
     * path below silently resolves inside app-private storage instead.
     */
    fun hasVisibleStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            // Below API 30 there is no MANAGE_EXTERNAL_STORAGE; legacy external storage plus
            // WRITE_EXTERNAL_STORAGE covers the same ground.
            Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED
        }
    }

    /** The `Emulation/` root. Configurable, defaulting to the top of shared storage. */
    fun getEmulationDirectory(): File {
        val root =
            if (hasVisibleStorageAccess()) {
                readConfiguredRoot()?.let { File(it) } ?: defaultVisibleRoot()
            } else {
                File(appContext.getExternalFilesDir(null), EMULATION_DIRECTORY)
            }
        return root.apply { mkdirs() }
    }

    /** Where the root *would* be, regardless of whether it is currently reachable. */
    fun getDefaultEmulationDirectory(): File = defaultVisibleRoot()

    fun setEmulationDirectory(directory: File) {
        SharedPreferencesHelper.getSharedPreferences(appContext)
            .edit()
            .putString(PREF_KEY_EMULATION_ROOT, directory.absolutePath)
            .apply()
    }

    /** Parent of the per-system save directories. Callers holding a game should pass its id. */
    fun getSavesDirectory(): File = emulationSubDirectory(SAVES_DIRECTORY)

    fun getSavesDirectory(systemId: String): File = systemSubDirectory(SAVES_DIRECTORY, systemId)

    /** Parent of the per-system state directories. */
    fun getStatesDirectory(): File = emulationSubDirectory(STATES_DIRECTORY)

    fun getStatesDirectory(systemId: String): File = systemSubDirectory(STATES_DIRECTORY, systemId)

    /** Per-game input remaps and viewport overrides (Phases 3-4). */
    fun getConfigsDirectory(): File = emulationSubDirectory(CONFIGS_DIRECTORY)

    fun getConfigsDirectory(systemId: String): File = systemSubDirectory(CONFIGS_DIRECTORY, systemId)

    /** Diagnostics output. Deliberately visible: it is how bugs get reported without adb. */
    fun getLogsDirectory(): File = emulationSubDirectory(LOGS_DIRECTORY)

    /**
     * State thumbnails stay in app-private storage. They are regenerated artefacts rather than
     * user data, so putting them in the visible tree would add clutter and sync traffic for
     * nothing.
     */
    fun getStatesPreviewDirectory(): File =
        File(appContext.getExternalFilesDir(null), "state-previews").apply {
            mkdirs()
        }

    fun getCoresDirectory(): File =
        File(appContext.filesDir, "cores").apply {
            mkdirs()
        }

    fun getSystemDirectory(): File =
        File(appContext.filesDir, "system").apply {
            mkdirs()
        }

    fun getInternalRomsDirectory(): File =
        File(appContext.getExternalFilesDir(null), "roms").apply {
            mkdirs()
        }

    @Deprecated("Use the external states directory")
    fun getInternalStatesDirectory(): File =
        File(appContext.filesDir, "states").apply {
            mkdirs()
        }

    /** Pre-RetroFork save location (flat), kept so the one-shot migration can find it. */
    fun getLegacySavesDirectory(): File = File(appContext.getExternalFilesDir(null), "saves")

    /** Pre-RetroFork state location, subdivided by core name rather than system id. */
    fun getLegacyStatesDirectory(): File = File(appContext.getExternalFilesDir(null), "states")

    private fun emulationSubDirectory(name: String): File =
        File(getEmulationDirectory(), name).apply {
            mkdirs()
        }

    private fun systemSubDirectory(
        name: String,
        systemId: String,
    ): File =
        File(emulationSubDirectory(name), EmulationTreePaths.sanitizeSystemId(systemId)).apply {
            mkdirs()
        }

    private fun readConfiguredRoot(): String? =
        SharedPreferencesHelper.getSharedPreferences(appContext)
            .getString(PREF_KEY_EMULATION_ROOT, null)
            ?.takeIf { it.isNotBlank() }

    private fun defaultVisibleRoot(): File =
        File(Environment.getExternalStorageDirectory(), EMULATION_DIRECTORY)

    companion object {
        const val PREF_KEY_EMULATION_ROOT = "retrofork_emulation_root"

        private const val EMULATION_DIRECTORY = "Emulation"
        private val SAVES_DIRECTORY = EmulationTreePaths.SAVES
        private val STATES_DIRECTORY = EmulationTreePaths.STATES
        private val CONFIGS_DIRECTORY = EmulationTreePaths.CONFIGS
        private val LOGS_DIRECTORY = EmulationTreePaths.LOGS
    }
}
