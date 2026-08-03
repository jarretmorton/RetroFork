package com.swordfish.lemuroid.app.shared.input.remap

import android.view.InputDevice
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.lib.input.remap.AnalogStickState
import com.swordfish.lemuroid.lib.input.remap.GameRemapConfig
import com.swordfish.lemuroid.lib.input.remap.RemapResolver
import com.swordfish.lemuroid.lib.input.remap.RemapStore
import com.swordfish.lemuroid.lib.input.remap.RemapTarget
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import timber.log.Timber

/**
 * The per-game remap in force for one play session.
 *
 * Loaded once at launch and then read-only: a config edited mid-game does not take effect until
 * the next launch, which is both simpler and less surprising than bindings mutating under the
 * player's hands.
 *
 * Holds the synthetic stick state too, since analog targets are meaningless without somewhere to
 * accumulate which directions are currently held.
 */
class RemapSession(
    private val systemId: String,
    private val gameFileName: String,
    private val store: RemapStore,
) {
    /**
     * Read on first use rather than loaded up front. A background load would race the input
     * flows, which start immediately — the first press of a game could miss its remap. The file
     * is a few hundred bytes and is read once, so paying for it inline is cheaper than the race.
     */
    private val config: GameRemapConfig? by lazy {
        store.load(systemId, gameFileName)
            ?.also { Timber.i("Loaded remap config for %s/%s", systemId, gameFileName) }
    }

    private val resolvedByDescriptor = mutableMapOf<String, RemapResolver.Resolved>()

    val analogState = AnalogStickState()

    val dpadDrivesLeftStick: Boolean?
        get() = config?.dpadDrivesLeftStick

    /** True when there is nothing to apply, so callers can skip the remap path entirely. */
    val isEmpty: Boolean
        get() = config == null

    /**
     * @param deviceDefaults the device's existing bindings, which the per-game config overrides
     *   rather than replaces.
     */
    fun targetFor(
        device: InputDevice?,
        keyCode: Int,
        deviceDefaults: Map<InputKey, RetroKey>,
    ): RemapTarget? {
        val descriptor = device?.descriptor ?: return null
        return resolvedFor(descriptor, deviceDefaults).bindings[keyCode]
    }

    fun analogMagnitude(device: InputDevice?): Float {
        val descriptor = device?.descriptor ?: return RemapResolver.DEFAULT_ANALOG_MAGNITUDE
        return resolvedFor(descriptor, emptyMap()).analogMagnitude
    }

    private fun resolvedFor(
        descriptor: String,
        deviceDefaults: Map<InputKey, RetroKey>,
    ): RemapResolver.Resolved =
        resolvedByDescriptor.getOrPut(descriptor) {
            val defaults =
                deviceDefaults.entries.mapNotNull { (inputKey, retroKey) ->
                    RemapBridge.targetForKeyCode(retroKey.keyCode)?.let { inputKey.keyCode to it }
                }.toMap()

            RemapResolver.resolve(defaults, config, descriptor, RemapBridge::keyCodeFromName)
                .also { resolved ->
                    // The only channel a user has for a typo in a hand-edited config. Silence
                    // here means a binding that simply does not work, with no way to find out why.
                    resolved.problems.forEach { Timber.w("Remap config: %s", it) }

                    // A config whose `devices` map is empty, or keyed by a descriptor this pad
                    // does not have, resolves to the defaults *silently* — indistinguishable from
                    // "the remap did not work" without this.
                    Timber.i(
                        "Remap resolved for %s: config covers [%s], %d default bindings, applied %s",
                        descriptor,
                        config?.devices?.keys?.joinToString().orEmpty(),
                        defaults.size,
                        config?.devices?.get(descriptor)?.bindings.orEmpty(),
                    )
                }
        }

    companion object {
        fun create(
            directoriesManager: DirectoriesManager,
            systemId: String,
            gameFileName: String,
        ): RemapSession =
            RemapSession(
                systemId = systemId,
                gameFileName = gameFileName,
                store = RemapStore(directoriesManager.getConfigsDirectory()),
            )
    }
}
