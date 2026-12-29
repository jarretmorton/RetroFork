package com.swordfish.lemuroid.lib.saves

import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What a game's cover says about its saves on this device. */
data class SaveMarks(val hasInGameSave: Boolean, val slots: Int)

/** Finds the saves of the whole library, listing each system's directories once. */
class SaveMarksReader(
    private val savesDirectory: (systemId: String) -> File,
    private val statesDirectory: (systemId: String) -> File,
) {
    constructor(directoriesManager: DirectoriesManager) :
        this(directoriesManager::getSavesDirectory, directoriesManager::getStatesDirectory)

    /** @return the marks by game id, without the games that have no saves. */
    suspend fun read(games: List<Game>): Map<Int, SaveMarks> =
        withContext(Dispatchers.IO) {
            games.groupBy { it.systemId }
                .flatMap { (systemId, systemGames) ->
                    val saves = filesByName(savesDirectory(systemId))
                    val states = filesByName(statesDirectory(systemId))
                    systemGames.map { it.id to marks(it, saves, states) }
                }
                .filter { (_, marks) -> marks.hasInGameSave || marks.slots > 0 }
                .toMap()
        }

    private fun marks(
        game: Game,
        saves: Map<String, File>,
        states: Map<String, File>,
    ) = SaveMarks(
        hasInGameSave = saves[SavesManager.getSaveRAMFileName(game)]?.let { !isBlank(it) } ?: false,
        slots =
            (0 until StatesManager.MAX_STATES)
                .count { StatesManager.getSlotSaveFileName(game, it) in states },
    )

    private fun filesByName(directory: File) = directory.listFiles().orEmpty().associateBy { it.name }

    /** Some cores write the memory of a game that has never saved, which is one byte repeated. */
    private fun isBlank(file: File): Boolean =
        runCatching {
            file.inputStream().buffered().use { input ->
                val first = input.read()
                var next = first
                while (next != END_OF_FILE && next == first) next = input.read()
                next == END_OF_FILE
            }
        }.getOrDefault(true)

    companion object {
        private const val END_OF_FILE = -1
    }
}
