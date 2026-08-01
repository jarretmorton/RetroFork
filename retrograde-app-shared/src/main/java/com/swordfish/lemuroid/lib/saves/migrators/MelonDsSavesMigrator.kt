package com.swordfish.lemuroid.lib.saves.migrators

import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import java.io.File

object MelonDsSavesMigrator : SavesMigrator {
    override fun loadPreviousSaveForGame(
        game: Game,
        directoriesManager: DirectoriesManager,
    ): ByteArray? {
        val previousSaveFileName = "${game.fileName.substringBeforeLast(".")}.sav"

        // Look in this system's directory first, then in the pre-RetroFork flat one, so a
        // .sav left behind before the storage move is still picked up.
        val candidates =
            listOf(
                File(directoriesManager.getSavesDirectory(game.systemId), previousSaveFileName),
                File(directoriesManager.getLegacySavesDirectory(), previousSaveFileName),
            )

        return candidates
            .firstOrNull { it.exists() && it.length() > 0 }
            ?.readBytes()
    }
}
