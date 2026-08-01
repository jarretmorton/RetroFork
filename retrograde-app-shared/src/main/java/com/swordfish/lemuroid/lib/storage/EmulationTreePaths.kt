package com.swordfish.lemuroid.lib.storage

import java.io.File

/**
 * The shape of the `Emulation/` tree, as pure functions of a root directory.
 *
 * Split out from [DirectoriesManager] so the layout can be tested on the JVM: the manager itself
 * needs an Android `Context`, and this is the part where a mistake would quietly send saves to
 * the wrong place.
 */
object EmulationTreePaths {
    const val SAVES = "saves"
    const val STATES = "states"
    const val CONFIGS = "configs"
    const val LOGS = "logs"

    fun saves(root: File): File = File(root, SAVES)

    fun saves(
        root: File,
        systemId: String,
    ): File = File(saves(root), sanitizeSystemId(systemId))

    fun states(root: File): File = File(root, STATES)

    fun states(
        root: File,
        systemId: String,
    ): File = File(states(root), sanitizeSystemId(systemId))

    fun configs(root: File): File = File(root, CONFIGS)

    fun configs(
        root: File,
        systemId: String,
    ): File = File(configs(root), sanitizeSystemId(systemId))

    fun logs(root: File): File = File(root, LOGS)

    /**
     * System ids come from Lemuroid's own tables and are already tame, but they end up as
     * directory names, so refuse anything that could climb out of the tree.
     */
    fun sanitizeSystemId(systemId: String): String {
        val cleaned = systemId.replace(UNSAFE_CHARACTERS, "_").trim()
        return cleaned.ifEmpty { "unknown" }
    }

    private val UNSAFE_CHARACTERS = Regex("[^A-Za-z0-9._-]")
}

/**
 * Naming rules for save state files, as written by [com.swordfish.lemuroid.lib.saves.StatesManager]:
 * `<game file name>.state`, `<game file name>.slotN` and `<game file name>.slotN.metadata`.
 */
object StateFileNaming {
    /**
     * `Zelda.gba.slot1.metadata` -> `Zelda`, which is the key the games table is indexed by
     * (`Game.fileName` minus its extension).
     */
    fun gameKeyFromStateFile(fileName: String): String {
        var name = fileName.removeSuffix(".metadata")
        name = name.replace(SLOT_SUFFIX, "")
        name = name.removeSuffix(".state")
        return name.substringBeforeLast(".")
    }

    private val SLOT_SUFFIX = Regex("\\.slot\\d+$")
}
