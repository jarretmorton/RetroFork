package com.swordfish.lemuroid.app.shared.input.remap

import android.content.Context
import android.view.KeyEvent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * The rearrangements that apply to every game, set once in gamepad settings.
 *
 * The same four the in-game controls screen offers per game — and for the same reasons — but
 * answered at the level most of them are actually asked at. A pad with no sticks has no sticks in
 * any game, and shoulder buttons that are the wrong way round on the hardware are the wrong way
 * round everywhere; making that a per-game decision meant re-making it for every ROM.
 *
 * A per-game config still wins where it says anything. These are the floor, not a ceiling: the
 * D-pad flags only apply where the game has left them unset, and the shoulder swaps go into the
 * device *defaults*, which per-game bindings then override in the usual way.
 *
 * Read from preferences on demand rather than held: they are Harmony-backed and therefore shared
 * with the game process, and [RemapSession] already re-reads everything when a game resumes.
 */
data class GlobalRemap(
    val dpadDrivesLeftStick: Boolean = false,
    val dpadDrivesRightStick: Boolean = false,
    val swapShoulderL: Boolean = false,
    val swapShoulderR: Boolean = false,
) {
    /** True when nothing is set, so callers can skip the whole path. */
    val isEmpty: Boolean
        get() = !dpadDrivesLeftStick && !dpadDrivesRightStick && !swapShoulderL && !swapShoulderR

    /**
     * A device's bindings with the shoulder swaps folded in.
     *
     * Applied here, in the device-binding space, rather than later against the remap targets —
     * which is the whole point of this class living where it does now. `InputDeviceManager` is the
     * one map that gamepad settings, the in-game controls screen and the running game all read, so
     * folding the swap in here is what makes those three agree. Applied on top of the stored
     * preference rather than written into it, so turning the switch off restores what was there.
     */
    fun applyTo(bindings: Map<InputKey, RetroKey>): Map<InputKey, RetroKey> {
        var result = bindings

        if (swapShoulderL) {
            result = result +
                (InputKey(KeyEvent.KEYCODE_BUTTON_L1) to RetroKey(KeyEvent.KEYCODE_BUTTON_L2)) +
                (InputKey(KeyEvent.KEYCODE_BUTTON_L2) to RetroKey(KeyEvent.KEYCODE_BUTTON_L1))
        }

        if (swapShoulderR) {
            result = result +
                (InputKey(KeyEvent.KEYCODE_BUTTON_R1) to RetroKey(KeyEvent.KEYCODE_BUTTON_R2)) +
                (InputKey(KeyEvent.KEYCODE_BUTTON_R2) to RetroKey(KeyEvent.KEYCODE_BUTTON_R1))
        }

        return result
    }

    companion object {
        fun read(context: Context): GlobalRemap {
            val preferences = SharedPreferencesHelper.getSharedPreferences(context)

            fun flag(id: Int): Boolean = preferences.getBoolean(context.getString(id), false)

            return GlobalRemap(
                dpadDrivesLeftStick = flag(R.string.pref_key_global_dpad_left_stick),
                dpadDrivesRightStick = flag(R.string.pref_key_global_dpad_right_stick),
                swapShoulderL = flag(R.string.pref_key_global_swap_shoulder_l),
                swapShoulderR = flag(R.string.pref_key_global_swap_shoulder_r),
            )
        }
    }
}
