package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.swordfish.lemuroid.lib.input.remap.ClipOnPads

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
