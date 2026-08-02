package com.swordfish.lemuroid.lib.input.remap

/**
 * Turns a [GameRemapConfig] plus the device's own defaults into the bindings a session actually
 * runs with.
 *
 * Deliberately pure: no Android types, no file I/O, no logging. Key-code names are resolved
 * through an injected lookup so the whole thing runs under a JVM unit test, which matters because
 * merge precedence is the sort of logic that is easy to get subtly wrong and impossible to debug
 * from a phone.
 */
object RemapResolver {
    /**
     * @param bindings key code → target, defaults with the per-game overrides applied.
     * @param problems human-readable notes about entries that were skipped. The caller logs
     *   these; they are the only way a user finds out a hand-edited config has a typo.
     */
    data class Resolved(
        val bindings: Map<Int, RemapTarget>,
        val analogMagnitude: Float,
        val dpadDrivesLeftStick: Boolean?,
        val problems: List<String> = emptyList(),
    )

    /**
     * @param defaults the device's existing bindings, which the config overrides rather than
     *   replaces. A game that rebinds one button keeps every other default.
     * @param deviceDescriptor which entry of [GameRemapConfig.devices] applies. A config can
     *   carry bindings for several pads; only the connected one is used.
     * @param keyCodeByName resolves `"KEYCODE_BUTTON_A"` to its integer. On Android this is
     *   `KeyEvent::keyCodeFromString`, returning `KEYCODE_UNKNOWN` for nonsense — which the
     *   caller should map to null.
     */
    fun resolve(
        defaults: Map<Int, RemapTarget>,
        config: GameRemapConfig?,
        deviceDescriptor: String,
        keyCodeByName: (String) -> Int?,
    ): Resolved {
        if (config == null) {
            return Resolved(defaults, DEFAULT_ANALOG_MAGNITUDE, null)
        }

        val problems = mutableListOf<String>()

        if (config.version > GameRemapConfig.VERSION) {
            // Not fatal. Forward-compatible fields are ignored by the parser anyway, and refusing
            // to load would strand a user who synced a config from a newer build.
            problems += "Config version ${config.version} is newer than ${GameRemapConfig.VERSION}; " +
                "unknown entries were ignored"
        }

        val device = config.devices[deviceDescriptor]

        if (device == null) {
            if (config.devices.isNotEmpty()) {
                problems += "No bindings for this controller ($deviceDescriptor); " +
                    "the config covers ${config.devices.keys.joinToString()}"
            }
            return Resolved(defaults, DEFAULT_ANALOG_MAGNITUDE, config.dpadDrivesLeftStick, problems)
        }

        val overrides = mutableMapOf<Int, RemapTarget>()

        device.bindings.forEach { (keyName, targetName) ->
            val keyCode = keyCodeByName(keyName)
            val target = RemapTarget.parse(targetName)

            when {
                keyCode == null -> problems += "Unknown key \"$keyName\""
                target == null -> problems += "Unknown target \"$targetName\" for $keyName"
                else -> overrides[keyCode] = target
            }
        }

        // Overrides win, defaults fill the rest. UNBOUND stays in the map on purpose: it is how a
        // config says "this button does nothing", which a plain absence cannot express.
        val merged = defaults + overrides

        return Resolved(
            bindings = merged,
            analogMagnitude = device.analogMagnitude.coerceIn(0f, 1f),
            dpadDrivesLeftStick = config.dpadDrivesLeftStick,
            problems = problems,
        )
    }

    const val DEFAULT_ANALOG_MAGNITUDE = 1.0f
}
