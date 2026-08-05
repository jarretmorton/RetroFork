package com.swordfish.lemuroid.app.shared.input.lemuroiddevice

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.inputKeysOf
import com.swordfish.lemuroid.app.shared.input.retroKeysOf
import com.swordfish.lemuroid.app.shared.input.supportsAllKeys
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType

class LemuroidInputDeviceGamePad(private val device: InputDevice) : LemuroidInputDevice {
    /**
     * Every face button maps to its own name: A is A, B is B, X is X, Y is Y.
     *
     * Upstream swapped A↔B and X↔Y here, and that was right for the pad it assumed. On an
     * Xbox-layout controller, `KEYCODE_BUTTON_A` is the *bottom* button, and the bottom button on
     * a SNES pad is B — so the swap preserved physical position at the cost of the printed label.
     *
     * The Pocket Taco is not that pad. It is physically SNES-style, and the probe capture recorded
     * at Gate 7 shows its labels and key codes agree: the button printed A emits
     * `KEYCODE_BUTTON_A`. Position and label therefore want the same answer, and the swap inverted
     * both — pressing the button marked A produced SNES B.
     *
     * This also removes a trap the controls screen had to work around: with the swap in place,
     * binding A to `RETRO_A` was a *change* and binding it to `RETRO_B` was the status quo, which
     * is why four correct-looking per-game bindings once produced four invisible outcomes. Any
     * config written under the old default still wins, as per-game configs always do.
     */
    override fun getDefaultBindings(): Map<InputKey, RetroKey> {
        return InputDeviceManager.OUTPUT_KEYS
            .associate {
                InputKey(it.keyCode) to getDefaultBindingForKey(device, it)
            }
    }

    private fun getDefaultBindingForKey(
        device: InputDevice,
        it: RetroKey,
    ): RetroKey {
        val defaultBinding =
            if (device.hasKeys(it.keyCode).first()) {
                RetroKey(it.keyCode)
            } else {
                RetroKey(KeyEvent.KEYCODE_UNKNOWN)
            }
        return defaultBinding
    }

    override fun isEnabledByDefault(appContext: Context): Boolean {
        return device.supportsAllKeys(MINIMAL_KEYS_DEFAULT_ENABLED)
    }

    override fun getSupportedShortcuts(): List<GameShortcutType> = GameShortcutType.values().toList()

    override fun isSupported(): Boolean {
        return sequenceOf(
            device.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD,
            device.supportsAllKeys(MINIMAL_SUPPORTED_KEYS),
            device.isVirtual.not(),
            device.controllerNumber > 0,
        ).all { it }
    }

    /**
     * Every key, including the ones this pad delivers as axes.
     *
     * Upstream hid any key the device reports through `AXES_MAP` — L2 and R2 on a pad with analog
     * triggers — reasoning that you cannot press an axis to assign it. True, but it made the two
     * remap screens disagree about whether L2 exists at all: the in-game controls screen lists
     * every `RemapTarget` regardless of the hardware, so a button you could rebind per game
     * vanished from the device-wide page.
     *
     * The useful direction works either way: assigning some *other* button to `RETRO_L2` is an
     * ordinary key capture. What still does not work is pressing the trigger itself as the source,
     * because `GamePadBindingActivity` listens for key events only — the same limitation the
     * in-game screen has, so at least the two are now honest about it together.
     */
    override fun getCustomizableKeys(): List<RetroKey> = CUSTOMIZABLE_KEYS

    companion object {
        private val MINIMAL_SUPPORTED_KEYS =
            inputKeysOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y,
            )

        private val MINIMAL_KEYS_DEFAULT_ENABLED =
            MINIMAL_SUPPORTED_KEYS +
                inputKeysOf(
                    KeyEvent.KEYCODE_BUTTON_START,
                    KeyEvent.KEYCODE_BUTTON_SELECT,
                )

        /**
         * In `RemapTarget`'s order, so this list and the in-game one read the same way down.
         *
         * Which means shoulders pair by side — L1, R1, then L2, R2 — rather than by hand. They are
         * two rows of two on the hardware and that is how the eye checks them; L1, L2, R1, R2 made
         * the two lists disagree about a pad that had not changed.
         */
        private val CUSTOMIZABLE_KEYS: List<RetroKey> =
            retroKeysOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_L1,
                KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_L2,
                KeyEvent.KEYCODE_BUTTON_R2,
                KeyEvent.KEYCODE_BUTTON_THUMBL,
                KeyEvent.KEYCODE_BUTTON_THUMBR,
                KeyEvent.KEYCODE_BUTTON_START,
                KeyEvent.KEYCODE_BUTTON_SELECT,
                KeyEvent.KEYCODE_BUTTON_MODE,
            )
    }
}
