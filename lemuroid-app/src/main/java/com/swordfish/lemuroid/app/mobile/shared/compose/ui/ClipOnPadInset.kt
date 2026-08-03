package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.Context
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.lib.input.remap.ClipOnPads
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * How much of the bottom of the screen a clipped-on controller is covering.
 *
 * **One number for the whole app.** The occlusion is a property of the controller and the phone,
 * not of any particular game or screen, so the library, the settings pages, the in-game menu and
 * the picture itself all read this.
 *
 * An earlier version derived the gameplay rectangle from the touch controls instead. That was
 * measuring a proxy: the touch pads are sized by a comfort slider for thumbs, so making the
 * on-screen buttons bigger would have shrunk the picture behind a pad that had not moved.
 *
 * Portrait only. The pad clips to what is the bottom edge in portrait; rotate the phone and that
 * edge becomes a side, where a bottom inset would help nothing.
 */
object ClipOnPadInset {
    /** A starting guess, not a measurement. The slider exists because the right value is unknown. */
    const val DEFAULT_DP = 96

    const val MAX_DP = 320

    /**
     * For callers outside composition. Reads the same preference the slider writes.
     *
     * Returns 0 when no clip-on pad is attached, so callers never have to ask twice.
     */
    fun currentDp(context: Context): Int =
        if (!anyClipOnPadAttached()) {
            0
        } else {
            SharedPreferencesHelper
                .getSharedPreferences(context)
                .getInt(context.getString(R.string.pref_key_clip_on_inset), DEFAULT_DP)
        }
}

/**
 * The inset to reserve right now: the stored value while a clip-on pad is attached in portrait,
 * zero otherwise.
 */
@Composable
fun rememberClipOnPadInset(): State<Dp> {
    val attached = rememberClipOnPadAttached()
    val stored = intPreferenceState(stringResource(R.string.pref_key_clip_on_inset), ClipOnPadInset.DEFAULT_DP)
    val isPortrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE

    return remember(attached, stored, isPortrait) {
        derivedStateOf {
            if (attached.value && isPortrait) stored.value.dp else 0.dp
        }
    }
}

/**
 * Whether a controller that physically covers the bottom of the screen is attached.
 *
 * Reactive rather than a setting: the pad clips on and off, and asking the user to toggle a
 * preference to match the hardware they are literally holding would be absurd. Uses the same
 * `InputManager` listener the rest of the input stack already relies on.
 */
@Composable
fun rememberClipOnPadAttached(): State<Boolean> {
    val context = LocalContext.current
    val attached = remember { mutableStateOf(anyClipOnPadAttached()) }

    DisposableEffect(context) {
        val inputManager = context.getSystemService(InputManager::class.java)

        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    attached.value = anyClipOnPadAttached()
                }

                override fun onInputDeviceChanged(deviceId: Int) {
                    attached.value = anyClipOnPadAttached()
                }

                override fun onInputDeviceRemoved(deviceId: Int) {
                    attached.value = anyClipOnPadAttached()
                }
            }

        inputManager?.registerInputDeviceListener(listener, null)
        onDispose { inputManager?.unregisterInputDeviceListener(listener) }
    }

    return attached
}

private fun anyClipOnPadAttached(): Boolean =
    runCatching {
        InputDevice.getDeviceIds()
            .map { InputDevice.getDevice(it) }
            .filterNotNull()
            .any { ClipOnPads.isClipOn(it.vendorId, it.productId) }
    }.getOrDefault(false)
