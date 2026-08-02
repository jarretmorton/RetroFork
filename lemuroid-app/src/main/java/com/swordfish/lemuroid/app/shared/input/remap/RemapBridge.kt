package com.swordfish.lemuroid.app.shared.input.remap

import android.view.KeyEvent
import com.swordfish.lemuroid.lib.input.remap.RemapTarget

/**
 * Translates between the remap vocabulary and Android key codes.
 *
 * Deliberately nothing but declarative tables and lookups. Every decision worth testing lives in
 * `retrograde-app-shared`, which is Android-free and unit tested; this file exists only because
 * `KeyEvent` constants cannot go there.
 */
object RemapBridge {
    /**
     * The libretro pad button each target drives. Lemuroid represents retro buttons as Android
     * key codes (see `RetroKey`), so these are what gets handed to `sendKeyEvent`.
     *
     * Analog and action targets are absent on purpose — they are not key presses and are handled
     * by the caller.
     */
    private val TARGET_TO_KEY_CODE: Map<RemapTarget, Int> =
        mapOf(
            RemapTarget.RETRO_A to KeyEvent.KEYCODE_BUTTON_A,
            RemapTarget.RETRO_B to KeyEvent.KEYCODE_BUTTON_B,
            RemapTarget.RETRO_X to KeyEvent.KEYCODE_BUTTON_X,
            RemapTarget.RETRO_Y to KeyEvent.KEYCODE_BUTTON_Y,
            RemapTarget.RETRO_L to KeyEvent.KEYCODE_BUTTON_L1,
            RemapTarget.RETRO_R to KeyEvent.KEYCODE_BUTTON_R1,
            RemapTarget.RETRO_L2 to KeyEvent.KEYCODE_BUTTON_L2,
            RemapTarget.RETRO_R2 to KeyEvent.KEYCODE_BUTTON_R2,
            RemapTarget.RETRO_L3 to KeyEvent.KEYCODE_BUTTON_THUMBL,
            RemapTarget.RETRO_R3 to KeyEvent.KEYCODE_BUTTON_THUMBR,
            RemapTarget.RETRO_START to KeyEvent.KEYCODE_BUTTON_START,
            RemapTarget.RETRO_SELECT to KeyEvent.KEYCODE_BUTTON_SELECT,
            RemapTarget.RETRO_UP to KeyEvent.KEYCODE_DPAD_UP,
            RemapTarget.RETRO_DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
            RemapTarget.RETRO_LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
            RemapTarget.RETRO_RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT,
        )

    private val KEY_CODE_TO_TARGET: Map<Int, RemapTarget> =
        TARGET_TO_KEY_CODE.entries.associate { (target, keyCode) -> keyCode to target }

    /** Null for analog and action targets, which are not sent as key events. */
    fun keyCodeFor(target: RemapTarget): Int? = TARGET_TO_KEY_CODE[target]

    /**
     * The target a device's existing binding corresponds to, so upstream per-device bindings can
     * seed the resolver's defaults. Null for a key code with no retro equivalent.
     */
    fun targetForKeyCode(keyCode: Int): RemapTarget? = KEY_CODE_TO_TARGET[keyCode]

    /**
     * Resolves `"KEYCODE_BUTTON_A"` to its integer. `keyCodeFromString` returns
     * [KeyEvent.KEYCODE_UNKNOWN] for anything it does not recognise — including the literal
     * string "KEYCODE_UNKNOWN" — so that is mapped to null and reported as a bad entry rather
     * than silently binding key code 0.
     */
    fun keyCodeFromName(name: String): Int? =
        KeyEvent.keyCodeFromString(name.trim())
            .takeIf { it != KeyEvent.KEYCODE_UNKNOWN }
}
