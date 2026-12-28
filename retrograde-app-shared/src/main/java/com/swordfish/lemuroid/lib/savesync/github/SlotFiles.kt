package com.swordfish.lemuroid.lib.savesync.github

import com.swordfish.lemuroid.lib.storage.EmulationTreePaths

/**
 * The files of a manual state, which belong together: the state itself, its details, and a picture.
 *
 * - `states/n64/Game.z64.slot1`
 * - `states/n64/Game.z64.slot1.metadata`
 * - `previews/mupen64plus_next_gles3/Game.z64.slot1.jpg`, by core, as on the device
 *
 * They have a branch of their own that holds only the latest of each, since they are large and
 * the slots are history enough.
 */
internal object SlotFiles {
    const val PREVIEWS = "previews"
    private const val METADATA = ".metadata"
    private const val PICTURE = ".jpg"

    fun state(
        system: String,
        gameFile: String,
        slot: Int,
    ) = "${EmulationTreePaths.STATES}/$system/$gameFile.slot$slot"

    fun metadata(state: String) = state + METADATA

    fun picture(
        core: String,
        state: String,
    ) = "$PREVIEWS/$core/${state.substringAfterLast("/")}$PICTURE"

    /** Only the four slots: the automatic state is never synced, nor anything else in there. */
    fun mayBeSynced(path: String): Boolean =
        when (path.substringBefore("/")) {
            EmulationTreePaths.STATES -> isSlot(path.removeSuffix(METADATA))
            PREVIEWS -> path.endsWith(PICTURE) && isSlot(path.removeSuffix(PICTURE))
            else -> true
        }

    fun isState(path: String) = path.startsWith("${EmulationTreePaths.STATES}/") && isSlot(path)

    /** Goes along with a state, and is not worth a word of its own. */
    fun isExtra(path: String) =
        path.startsWith("$PREVIEWS/") || (path.startsWith("${EmulationTreePaths.STATES}/") && !isSlot(path))

    /** The same for the files of one slot, so that they can go in one commit. */
    fun group(path: String): String =
        if (isState(path) || isExtra(path)) {
            path.substringAfterLast("/").removeSuffix(METADATA).removeSuffix(PICTURE)
        } else {
            path
        }

    private fun isSlot(path: String) = SLOT.containsMatchIn(path)

    private val SLOT = Regex("\\.slot[1-4]$")
}
