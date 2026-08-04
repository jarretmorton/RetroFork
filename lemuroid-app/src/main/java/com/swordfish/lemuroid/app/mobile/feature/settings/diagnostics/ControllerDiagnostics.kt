package com.swordfish.lemuroid.app.mobile.feature.settings.diagnostics

import android.os.Build
import android.view.InputDevice

/**
 * What the attached controllers report about themselves, battery included.
 *
 * Here before any battery indicator is built, deliberately. Android only exposes gamepad battery
 * through `InputDevice.getBatteryState()`, added in **API 34**, and even then only if the pad
 * advertises it over HID — plenty do not. Whether the Pocket Taco is one of them decides whether
 * an indicator is worth drawing at all, and this is a cheaper way to find out than shipping a UI
 * and watching it stay empty.
 */
object ControllerDiagnostics {
    fun describe(): String {
        val devices =
            runCatching {
                InputDevice.getDeviceIds()
                    .map { InputDevice.getDevice(it) }
                    .filterNotNull()
                    .filter { it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD }
            }.getOrDefault(emptyList())

        if (devices.isEmpty()) {
            return "No gamepad attached."
        }

        return devices.joinToString("\n\n") { device ->
            buildString {
                appendLine(device.name)
                appendLine("  vendor ${device.vendorId}  product ${device.productId}")
                appendLine("  descriptor ${device.descriptor}")
                append("  battery: ${batteryOf(device)}")
            }
        }
    }

    private fun batteryOf(device: InputDevice): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return "unavailable — needs Android 14, this device is API ${Build.VERSION.SDK_INT}"
        }

        return runCatching {
            val state = device.batteryState
            if (state == null || !state.isPresent) {
                "not reported by this pad"
            } else {
                // capacity is 0..1; status is BatteryManager.BATTERY_STATUS_*.
                "${(state.capacity * 100).toInt()}%  (status ${state.status})"
            }
        }.getOrElse { "could not read: ${it.message}" }
    }
}
