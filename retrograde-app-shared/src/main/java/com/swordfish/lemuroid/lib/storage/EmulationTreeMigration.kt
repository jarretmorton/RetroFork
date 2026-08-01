package com.swordfish.lemuroid.lib.storage

import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/**
 * Moves saves and states from Lemuroid's app-private layout into RetroFork's visible
 * `Emulation/` tree. Runs at most once — a marker file in the tree records that it is done.
 *
 * The old layout cannot simply be copied across, because the destination is keyed differently:
 *
 * | | old | new |
 * |---|---|---|
 * | saves  | flat: `saves/Game.srm`        | `saves/<systemId>/Game.srm`  |
 * | states | by core: `states/<core>/File` | `states/<systemId>/File`     |
 *
 * Neither old path records a system id, and core name cannot supply one (mgba serves both GB
 * and GBA). So the games database is consulted to map each file back to its game. Anything with
 * no matching game — a save for a ROM that has since been deleted, say — is parked in
 * `_unsorted/` rather than being guessed at or dropped.
 *
 * Files are copied and verified before the original is removed, so an interrupted migration
 * loses nothing; at worst it leaves a duplicate that the next run reconciles.
 */
class EmulationTreeMigration(
    private val directoriesManager: DirectoriesManager,
    private val retrogradeDatabase: RetrogradeDatabase,
) {
    data class Result(
        val migratedSaves: Int,
        val migratedStates: Int,
        val unsorted: Int,
        val skipped: Boolean,
    )

    suspend fun runIfNeeded(): Result =
        withContext(Dispatchers.IO) {
            val marker = File(directoriesManager.getEmulationDirectory(), MARKER_FILE)
            if (marker.exists()) {
                return@withContext Result(0, 0, 0, skipped = true)
            }

            // Doing this without the visible tree would migrate into app-private storage and
            // then mark itself done, so the real migration would never happen.
            if (!directoriesManager.hasVisibleStorageAccess()) {
                Timber.i("Storage migration deferred: no access to the visible tree yet.")
                return@withContext Result(0, 0, 0, skipped = true)
            }

            Timber.i("Starting one-shot migration into the Emulation tree.")

            val systemIdByBaseName =
                runCatching {
                    retrogradeDatabase.gameDao()
                        .selectAll()
                        .associate { it.fileName.substringBeforeLast(".") to it.systemId }
                }.getOrElse {
                    Timber.w(it, "Could not read the games database; everything will be unsorted.")
                    emptyMap()
                }

            var unsorted = 0

            val migratedSaves =
                migrateFiles(
                    source = directoriesManager.getLegacySavesDirectory(),
                    recursive = false,
                ) { file ->
                    val systemId = systemIdByBaseName[file.nameWithoutExtension]
                    if (systemId != null) {
                        directoriesManager.getSavesDirectory(systemId)
                    } else {
                        unsorted++
                        unsortedDirectory(directoriesManager.getSavesDirectory())
                    }
                }

            val migratedStates =
                migrateFiles(
                    source = directoriesManager.getLegacyStatesDirectory(),
                    recursive = true,
                ) { file ->
                    // State files are "<Game.ext>.state" / "<Game.ext>.slot1[.metadata]", so the
                    // game's file name is the leading portion before the first state suffix.
                    val systemId = systemIdByBaseName[StateFileNaming.gameKeyFromStateFile(file.name)]
                    if (systemId != null) {
                        directoriesManager.getStatesDirectory(systemId)
                    } else {
                        unsorted++
                        unsortedDirectory(directoriesManager.getStatesDirectory())
                    }
                }

            marker.writeText("Migrated into the Emulation tree. Delete this file to run again.\n")

            Timber.i(
                "Migration finished: %d saves, %d states, %d unsorted.",
                migratedSaves,
                migratedStates,
                unsorted,
            )

            Result(migratedSaves, migratedStates, unsorted, skipped = false)
        }

    private fun migrateFiles(
        source: File,
        recursive: Boolean,
        destinationFor: (File) -> File,
    ): Int {
        if (!source.isDirectory) {
            return 0
        }

        val files =
            if (recursive) {
                source.walkTopDown().filter { it.isFile }
            } else {
                source.listFiles()?.asSequence()?.filter { it.isFile } ?: emptySequence()
            }

        var moved = 0
        files.forEach { file ->
            runCatching {
                val destination = File(destinationFor(file), file.name)
                if (destination.exists() && destination.length() == file.length()) {
                    file.delete()
                    return@runCatching
                }
                file.copyTo(destination, overwrite = true)
                if (destination.length() == file.length()) {
                    destination.setLastModified(file.lastModified())
                    file.delete()
                    moved++
                } else {
                    Timber.w("Short copy migrating %s; leaving the original alone.", file.name)
                }
            }.onFailure {
                Timber.w(it, "Could not migrate %s", file.absolutePath)
            }
        }
        return moved
    }

    private fun unsortedDirectory(parent: File): File = File(parent, UNSORTED_DIRECTORY).apply { mkdirs() }

    companion object {
        private const val MARKER_FILE = ".retrofork-migrated"
        private const val UNSORTED_DIRECTORY = "_unsorted"
    }
}
