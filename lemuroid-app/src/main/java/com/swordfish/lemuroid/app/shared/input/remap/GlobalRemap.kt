package com.swordfish.lemuroid.app.shared.input.remap

import android.content.Context
import android.view.KeyEvent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.input.remap.RemapTarget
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
     * The device's own bindings with the shoulder swaps folded in.
     *
     * Written as an override of the target rather than an exchange of whatever the two keys
     * currently do, which is what the in-game version writes into a config — one meaning, one
     * result, whichever way in was used.
     */
    fun applyTo(defaults: Map<Int, RemapTarget>): Map<Int, RemapTarget> {
        var result = defaults

        if (swapShoulderL) {
            result = result +
                (KeyEvent.KEYCODE_BUTTON_L1 to RemapTarget.RETRO_L2) +
                (KeyEvent.KEYCODE_BUTTON_L2 to RemapTarget.RETRO_L)
        }

        if (swapShoulderR) {
            result = result +
                (KeyEvent.KEYCODE_BUTTON_R1 to RemapTarget.RETRO_R2) +
                (KeyEvent.KEYCODE_BUTTON_R2 to RemapTarget.RETRO_R)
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
