package com.swordfish.lemuroid.ext.feature.savesync

/**
 * The sync decision, separated from the I/O that carries it out so it can be tested on the JVM.
 *
 * This is the part where a mistake silently destroys save data, and the emulator smoke test does
 * not run on this repo's CI — so it needs to be reachable by unit tests rather than only by a
 * human doing an install cycle.
 */
object SyncPlanner {
    enum class Action {
        /** Remote has it, we do not: pull it down. */
        DOWNLOAD_NEW,

        /** We have it, remote does not: push it up. */
        UPLOAD_NEW,

        /** Both have it, ours is newer. */
        UPLOAD_UPDATED,

        /** Both have it, theirs is newer. */
        DOWNLOAD_UPDATED,

        /** Same on both sides. */
        NOTHING,
    }

    /**
     * @param remoteLastModified epoch millis, or null when the file is not on OneDrive.
     * @param localLastModified epoch millis, or null when the file is not on the device.
     *
     * Timestamps are compared at **second** precision. Graph stores no sub-second component, so a
     * file uploaded and then re-read would otherwise look perpetually different from its own copy
     * and ping-pong between the two sides forever.
     */
    fun decide(
        remoteLastModified: Long?,
        localLastModified: Long?,
    ): Action {
        if (remoteLastModified == null && localLastModified == null) return Action.NOTHING
        if (localLastModified == null) return Action.DOWNLOAD_NEW
        if (remoteLastModified == null) return Action.UPLOAD_NEW

        val remoteSeconds = remoteLastModified / 1000
        val localSeconds = localLastModified / 1000

        return when {
            localSeconds == remoteSeconds -> Action.NOTHING
            localSeconds > remoteSeconds -> Action.UPLOAD_UPDATED
            else -> Action.DOWNLOAD_UPDATED
        }
    }

    /**
     * Restricts a key set to the given top-level directories (system ids). A null filter means
     * "everything", which is what saves and configs use.
     */
    fun filterKeys(
        keys: Set<String>,
        systemIds: Set<String>?,
    ): Set<String> {
        if (systemIds == null) return keys
        return keys.filterTo(mutableSetOf()) { key ->
            systemIds.any { key == it || key.startsWith("$it/") }
        }
    }
}
