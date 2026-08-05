package com.swordfish.lemuroid.lib.savesync

import android.app.Activity
import android.content.Context
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem

abstract class SaveSyncManager {
    abstract fun getProvider(): String

    abstract fun getSettingsActivity(): Class<out Activity>?

    abstract fun isSupported(): Boolean

    abstract fun isConfigured(): Boolean

    abstract fun getLastSyncInfo(): String

    abstract fun getConfigInfo(): String

    /**
     * Preference keys whose values change what [isConfigured] and [getConfigInfo] report.
     *
     * Settings watches these so its state follows the connection rather than sampling it at
     * moments that happen to be convenient — sign-in completes asynchronously, and the screen it
     * returns to can easily be resumed before the tokens have landed.
     *
     * Empty by default: a provider whose configuration lives somewhere other than preferences
     * simply has nothing to offer here.
     */
    open fun configurationKeys(): Set<String> = emptySet()

    abstract suspend fun sync(cores: Set<CoreID>)

    abstract fun computeSavesSpace(): String

    abstract fun computeStatesSpace(core: CoreID): String

    fun getDisplayNameForCore(
        context: Context,
        coreID: CoreID,
    ): String {
        val systems = GameSystem.findSystemForCore(coreID)
        val systemHasMultipleCores = systems.any { it.systemCoreConfigs.size > 1 }

        val chunks =
            mutableListOf<String>().apply {
                add(systems.joinToString(", ") { context.getString(it.shortTitleResId) })

                if (systemHasMultipleCores) {
                    add(coreID.coreDisplayName)
                }

                add(computeStatesSpace(coreID))
            }

        return chunks.joinToString(" - ")
    }
}
