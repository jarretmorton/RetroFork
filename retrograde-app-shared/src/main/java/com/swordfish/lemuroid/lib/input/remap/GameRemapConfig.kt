package com.swordfish.lemuroid.lib.input.remap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Per-game input and viewport overrides, stored as
 * `Emulation/configs/<systemId>/<GameFileName>.remap.json`.
 *
 * Two properties drive the whole design:
 *
 * 1. **It is meant to be hand-edited.** PLAN.md's Gate 7 explicitly requires opening one of these
 *    in a text editor, swapping two buttons and having it take effect. So keys are the key-code
 *    *names* the probe prints (`KEYCODE_BUTTON_A`), not raw integers, and unknown entries are
 *    ignored rather than fatal.
 * 2. **It is partial.** Anything absent inherits the device default. That is what makes a config
 *    readable — a file that swaps A and B should contain two lines, not forty.
 */
@Serializable
data class GameRemapConfig(
    val version: Int = VERSION,
    val viewport: ViewportConfig? = null,
    /**
     * Force the D-pad to drive the left analog stick as well as the D-pad, for this game.
     *
     * Null means "leave the system default alone". This exists because the Pocket Taco has no
     * sticks: on N64 and friends the emulated left stick is otherwise dead. It reuses the
     * `mergeDPADAndLeftStickEvents` path that 21 other systems already run through, so there is
     * no bespoke synthesis behind it. The stick it produces is digital — full deflection or
     * nothing — which is why this is per-game and not global.
     */
    val dpadDrivesLeftStick: Boolean? = null,
    /**
     * As [dpadDrivesLeftStick], for the right stick.
     *
     * Separate rather than an enum because a game can legitimately want both: the D-pad steering
     * and the camera at once is odd, but it is the caller's call, not the schema's.
     */
    val dpadDrivesRightStick: Boolean? = null,
    val devices: Map<String, DeviceRemap> = emptyMap(),
) {
    companion object {
        /**
         * 2 since `dpadDrivesRightStick` was added.
         *
         * Bumped rather than slipped in, precisely because `ignoreUnknownKeys` would let an older
         * build load such a file with the new key silently dropped — the misread this version
         * check exists to prevent. Files written as version 1 still load; only *newer* is refused.
         */
        const val VERSION = 2

        const val FILE_SUFFIX = ".remap.json"

        private val pretty = Json { prettyPrint = true }

        /**
         * Lenient on read: `ignoreUnknownKeys` so a config written by a later version still
         * loads, and `isLenient` so a hand-typed file survives small syntax slips.
         */
        private val lenient =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
            }

        fun toJson(config: GameRemapConfig): String = pretty.encodeToString(serializer(), config)

        /** Null on anything this build must not act on — a bad config never stops a game launching. */
        fun fromJsonOrNull(text: String): GameRemapConfig? = (parse(text) as? ParseResult.Success)?.config

        /**
         * Reading a config, with the reason when it cannot be used.
         *
         * `ignoreUnknownKeys` is what makes a hand-edited file forgiving, and it is also why a
         * newer schema is dangerous rather than merely unsupported: a v2 file would parse
         * *successfully* here, with every v2-only key silently dropped, and the result would look
         * exactly like a config the user had written differently. Refusing it outright is the only
         * honest option — the file may say "unbind Start" in a way this build cannot see.
         */
        fun parse(text: String): ParseResult {
            val config =
                runCatching { lenient.decodeFromString(serializer(), text) }.getOrNull()
                    ?: return ParseResult.Malformed

            return if (config.version > VERSION) {
                ParseResult.TooNew(config.version)
            } else {
                ParseResult.Success(config)
            }
        }

        /**
         * The file name for a ROM. Uses the full ROM file name including its extension, because
         * that is what makes `Super Mario World.smc` and `Super Mario World.sfc` distinct, and it
         * matches how states are already named in the tree.
         */
        fun fileNameFor(gameFileName: String): String = "$gameFileName$FILE_SUFFIX"
    }

    sealed interface ParseResult {
        data class Success(val config: GameRemapConfig) : ParseResult

        /** Written by a newer build. Refused rather than half-read. */
        data class TooNew(val version: Int) : ParseResult

        /** Not JSON, or not this shape at all. */
        data object Malformed : ParseResult
    }
}

@Serializable
data class DeviceRemap(
    /**
     * Key-code name → [RemapTarget] name, e.g. `"KEYCODE_BUTTON_L1": "RETRO_L2"`. Strings on both
     * sides so the file reads as English and survives round-tripping through a text editor.
     */
    val bindings: Map<String, String> = emptyMap(),
    /** Deflection applied to `ANALOG_*` bindings, 0..1. */
    val analogMagnitude: Float = 1.0f,
)

@Serializable
data class ViewportConfig(
    val portrait: ViewportPlacement? = null,
    val landscape: ViewportPlacement? = null,
)

@Serializable
data class ViewportPlacement(
    val anchor: String = ANCHOR_CENTER,
    val heightPct: Int = 100,
    val offsetYPx: Int = 0,
) {
    companion object {
        const val ANCHOR_TOP = "top"
        const val ANCHOR_CENTER = "center"
        const val ANCHOR_BOTTOM = "bottom"

        val ANCHORS = setOf(ANCHOR_TOP, ANCHOR_CENTER, ANCHOR_BOTTOM)
    }
}
