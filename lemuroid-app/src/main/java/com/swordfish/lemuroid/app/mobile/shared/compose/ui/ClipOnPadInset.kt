package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.SharedPreferences
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.swordfish.lemuroid.R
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
    /**
     * Measured by eye on the Pocket Taco. Was 250 until the dead strips below the content and the
     * navigation bar were removed — the app now ends where the number says it does, so the number
     * had to grow by roughly what those strips were adding.
     */
    const val DEFAULT_DP = 300

    const val MAX_DP = 320

    /**
     * Coarse enough to drive with a thumb or a D-pad, fine enough to tune by eye — and a divisor
     * of both [MAX_DP] and [DEFAULT_DP], so the default sits exactly on the grid rather than
     * between two stops.
     */
    const val STEP_DP = 10

    /**
     * Intervals between the slider's endpoints. Material's `steps` counts the stops *between* the
     * ends, so this is one less than the number of intervals — getting that wrong is what made the
     * slider land on different values going up and coming down: with 41 intervals across 320dp the
     * stops fell every 7.8dp, none of them whole numbers, and truncation then rounded each one
     * differently depending on which side it was approached from.
     */
    const val SLIDER_STEPS = MAX_DP / STEP_DP - 1

    /** The nearest stop. Idempotent, so a value never drifts by being set twice. */
    fun snap(dp: Int): Int = (Math.round(dp.toFloat() / STEP_DP) * STEP_DP).coerceIn(0, MAX_DP)
}

/**
 * The inset to reserve right now: the stored value while a clip-on pad is attached in portrait,
 * zero otherwise.
 */
@Composable
fun rememberClipOnPadInset(): State<Dp> {
    val attached = rememberClipOnPadAttached()
    val stored = rememberClipOnPadInsetSetting()
    val isPortrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE

    return remember(attached, stored, isPortrait) {
        derivedStateOf {
            if (attached.value && isPortrait) stored.value.dp else 0.dp
        }
    }
}

/**
 * Bottom padding that lifts something out from behind a clip-on pad.
 *
 * For dialogs, sheets and the activities that open on top of the app — none of which are inside the
 * scaffold, so none of which inherit its padding. A dialog is centred in its window, so padding
 * equal to the inset moves it up by half of that, which is exactly the distance between the centre
 * of the screen and the centre of what is left of it.
 */
@Composable
fun Modifier.clipOnPadPadding(): Modifier = this.padding(bottom = rememberClipOnPadInset().value)

/**
 * The stored inset, readable and writable, and **live in both directions**.
 *
 * The obvious `intPreferenceState` will not do here. It caches the value in its own
 * `mutableStateOf` and never listens for outside changes, so the slider and the library each held
 * a private copy of the same preference: dragging one left the other showing a stale number until
 * something rebuilt it. Registering a change listener is what makes every reader — including the
 * one in the game process, since these preferences are Harmony-backed and therefore multi-process
 * — see a write as it happens.
 */
@Composable
fun rememberClipOnPadInsetSetting(): MutableState<Int> {
    val preferences = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val key = stringResource(R.string.pref_key_clip_on_inset)

    val backing =
        remember(key) {
            mutableStateOf(preferences.getInt(key, ClipOnPadInset.DEFAULT_DP))
        }

    DisposableEffect(key) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { changedPreferences, changedKey ->
                if (changedKey == key) {
                    backing.value = changedPreferences.getInt(key, ClipOnPadInset.DEFAULT_DP)
                }
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    return remember(backing, key) { StoredIntState(backing, preferences, key) }
}

/** Writes through to the preference; reads come back through the change listener. */
private class StoredIntState(
    private val backing: MutableState<Int>,
    private val preferences: SharedPreferences,
    private val key: String,
) : MutableState<Int> by backing {
    override var value: Int
        get() = backing.value
        set(value) {
            backing.value = value
            preferences.edit { putInt(key, value) }
        }

    override fun component1(): Int = value

    override fun component2(): (Int) -> Unit = { value = it }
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
