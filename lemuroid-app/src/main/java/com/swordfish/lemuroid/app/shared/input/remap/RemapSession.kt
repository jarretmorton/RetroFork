package com.swordfish.lemuroid.app.shared.input.remap

import android.content.Context
import android.view.InputDevice
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.lib.input.remap.AnalogStickState
import com.swordfish.lemuroid.lib.input.remap.GameRemapConfig
import com.swordfish.lemuroid.lib.input.remap.RemapResolver
import com.swordfish.lemuroid.lib.input.remap.RemapStore
import com.swordfish.lemuroid.lib.input.remap.RemapTarget
import com.swordfish.lemuroid.lib.input.remap.ViewportPlacement
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber

/**
 * The per-game remap in force for one play session.
 *
 * Re-read whenever the game is resumed, which is how an edit made in the in-game controls screen
 * takes effect straight away. The first version deliberately read once per launch, reasoning that
 * bindings should not change under the player's hands — but the only way to edit them *is* the
 * in-game menu, so that reasoning was backwards: a change made there is intentional by
 * definition. Requiring a quit-and-relaunch made a working remap look like a broken one.
 *
 * Holds the synthetic stick state too, since analog targets are meaningless without somewhere to
 * accumulate which directions are currently held.
 */
class RemapSession(
    private val systemId: String,
    private val gameFileName: String,
    private val store: RemapStore,
    private val readGlobals: () -> GlobalRemap = { GlobalRemap() },
) {
    private val revisionFlow = MutableStateFlow(0)

    /**
     * Bumped on every [invalidate].
     *
     * Reloading the config is not enough on its own: the viewport is computed in a `LaunchedEffect`
     * keyed on layout and orientation, and returning from the menu changes neither — so the fresh
     * value was read and then ignored. Observing this gives the screen something to key on.
     */
    val revision: StateFlow<Int> = revisionFlow

    private var cachedConfig: GameRemapConfig? = null

    private var loaded = false

    /**
     * Read on first use rather than loaded up front. A background load would race the input
     * flows, which start immediately — the first press of a game could miss its remap. The file
     * is a few hundred bytes, so paying for it inline is cheaper than the race.
     */
    private val config: GameRemapConfig?
        @Synchronized
        get() {
            if (!loaded) {
                cachedConfig =
                    when (val result = store.loadDetailed(systemId, gameFileName)) {
                        null -> null

                        is GameRemapConfig.ParseResult.Success -> {
                            Timber.i("Loaded remap config for %s/%s", systemId, gameFileName)
                            result.config
                        }

                        // Loud, because the alternative is a game that quietly ignores a file the
                        // user can see sitting in the Emulation tree.
                        is GameRemapConfig.ParseResult.TooNew -> {
                            Timber.w(
                                "Ignoring remap config for %s/%s: schema version %d, this build reads %d",
                                systemId,
                                gameFileName,
                                result.version,
                                GameRemapConfig.VERSION,
                            )
                            null
                        }

                        GameRemapConfig.ParseResult.Malformed -> {
                            Timber.w("Ignoring unreadable remap config for %s/%s", systemId, gameFileName)
                            null
                        }
                    }
                loaded = true
            }
            return cachedConfig
        }

    private var cachedGlobals: GlobalRemap? = null

    /** Cached alongside the config, and dropped with it, so both are re-read when a game resumes. */
    private val globals: GlobalRemap
        @Synchronized
        get() = cachedGlobals ?: readGlobals().also { cachedGlobals = it }

    private val resolvedByDescriptor = mutableMapOf<String, RemapResolver.Resolved>()

    /**
     * Drops everything so the next lookup re-reads from disk. Called when the game resumes, so an
     * edit in the controls screen — or a hand edit made while the game sat in the background —
     * applies without a relaunch.
     *
     * The stick state is cleared too: a direction held when the bindings changed would otherwise
     * stay deflected with nothing left to release it.
     */
    @Synchronized
    fun invalidate() {
        loaded = false
        cachedConfig = null
        cachedGlobals = null
        resolvedByDescriptor.clear()
        analogState.releaseAll()
        revisionFlow.value += 1
    }

    val analogState = AnalogStickState()

    /**
     * Null still means "leave the controller config's own `mergeDPADAndLeftStickEvents` alone", so
     * the global flag can only turn this on — switching it off would be a third state the callers
     * below do not have, and would silently override a system that merges by design.
     */
    val dpadDrivesLeftStick: Boolean?
        get() = config?.dpadDrivesLeftStick ?: true.takeIf { globals.dpadDrivesLeftStick }

    val dpadDrivesRightStick: Boolean?
        get() = config?.dpadDrivesRightStick ?: true.takeIf { globals.dpadDrivesRightStick }

    /**
     * The viewport for an orientation, or null to leave the layout's own placement alone.
     *
     * Per-orientation because a rectangle that clears a pad clipped to the bottom of a portrait
     * screen has no meaning once the phone is turned sideways.
     */
    fun viewport(isLandscape: Boolean): ViewportPlacement? =
        config?.viewport?.let { if (isLandscape) it.landscape else it.portrait }

    /** True when there is nothing to apply, so callers can skip the remap path entirely. */
    val isEmpty: Boolean
        get() = config == null && globals.isEmpty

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
            // No global swap applied here any more: `deviceDefaults` arrives from
            // InputDeviceManager with it already folded in, which is what stopped the two settings
            // screens disagreeing with the game. Per-game overrides still win, because
            // RemapResolver merges them over these defaults.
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
            context: Context,
            directoriesManager: DirectoriesManager,
            systemId: String,
            gameFileName: String,
        ): RemapSession =
            RemapSession(
                systemId = systemId,
                gameFileName = gameFileName,
                store = RemapStore(directoriesManager.getConfigsDirectory()),
                readGlobals = { GlobalRemap.read(context) },
            )
    }
}
