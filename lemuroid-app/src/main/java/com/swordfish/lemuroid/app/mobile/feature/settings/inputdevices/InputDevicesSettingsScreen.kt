package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.InputDevice
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadBindingActivity
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadShortcutBindingActivity
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ConfirmResetDialog
import com.swordfish.lemuroid.app.shared.input.InputBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.settings.liveBooleanPreferenceState
import com.swordfish.lemuroid.lib.input.remap.ClipOnPads

@Composable
fun InputDevicesSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: InputDevicesSettingsViewModel,
    onBack: () -> Unit,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State())
            .value

    // The inset first and on its own: it describes the phone-and-pad pair rather than any one
    // device, and it is the setting that changes what the rest of the app looks like.
    //
    // Then one card per pad, each headed by its own switch. Everything below that switch is what
    // the pad *does*, so turning it off collapses the card to the switch alone — a disabled pad
    // has nothing worth configuring, and leaving its rows on screen invited edits that would do
    // nothing.
    LemuroidSettingsPage(
        modifier = modifier.fillMaxSize(),
        title = stringResource(R.string.settings_title_gamepad_settings),
        onBack = onBack,
    ) {
        ClipOnInsetCategory()

        state.devices.forEach { deviceView ->
            // `bindings` only ever holds enabled devices, so a missing entry *is* "switched off".
            val enabled =
                state.bindings.entries.firstOrNull {
                    InputDeviceManager.computeEnabledGamePadPreference(it.key) == deviceView.key
                }

            DeviceCategory(deviceView, enabled?.key, enabled?.value, viewModel)
        }
    }
}

@Composable
private fun ClipOnInsetCategory() {
    LemuroidCardSettingsGroup {
        ClipOnInsetSetting()
    }
}

@Composable
private fun DeviceCategory(
    deviceView: InputDevicesSettingsViewModel.DeviceView,
    device: InputDevice?,
    bindings: InputDevicesSettingsViewModel.BindingsView?,
    viewModel: InputDevicesSettingsViewModel,
) {
    LemuroidCardSettingsGroup {
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(key = deviceView.key, default = deviceView.enabledByDefault),
            title = { Text(text = deviceView.name) },
        )

        // Directly under the pad's own switch, and only for a pad that clips on: a controller you
        // put down somewhere is not one you want summoning the app every time it wakes up.
        if (device != null && ClipOnPads.isClipOn(device.vendorId, device.productId)) {
            LaunchOnConnectSetting()
        }

        if (device == null || bindings == null) {
            return@LemuroidCardSettingsGroup
        }

        Divider(modifier = Modifier.padding(vertical = 8.dp))

        DeviceBindingCategory(device, bindings, viewModel)
    }
}

/**
 * Offers to open the app when this pad connects.
 *
 * The switch asks for `BLUETOOTH_CONNECT` the moment it is turned on rather than at startup —
 * nothing else in the app wants Bluetooth, so asking before there is a reason would be asking for
 * no reason. A refusal turns the switch back off, because a setting that is on and does nothing is
 * worse than one that is off.
 */
@Composable
private fun LaunchOnConnectSetting() {
    val state = booleanPreferenceState(R.string.pref_key_launch_on_controller_connect, false)
    val context = LocalContext.current

    val permissionRequest =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            state.value = granted
        }

    LemuroidSettingsSwitch(
        state = state,
        title = { Text(text = stringResource(R.string.settings_title_launch_on_connect)) },
        subtitle = { Text(text = stringResource(R.string.settings_description_launch_on_connect)) },
        onCheckedChange = { checked ->
            if (checked && !hasBluetoothConnectPermission(context)) {
                permissionRequest.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }
        },
    )
}

/** Below API 31 the permission does not exist and the broadcast arrives without it. */
private fun hasBluetoothConnectPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

@Composable
private fun DeviceBindingCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
    viewModel: InputDevicesSettingsViewModel,
) {
    val context = LocalContext.current
    val customizableKeys = device.getLemuroidInputDevice().getCustomizableKeys()
    var askBeforeReset by remember { mutableStateOf(false) }

    if (askBeforeReset) {
        ConfirmResetDialog(
            title = stringResource(R.string.controller_reset_question),
            paragraphs = listOf(stringResource(R.string.controller_reset_clears)),
            onConfirm = { viewModel.resetAllBindings() },
            onDismiss = { askBeforeReset = false },
        )
    }

    Column {
        // Swaps lead the assignments, as they do in the in-game screen. They answer "how is this
        // pad wired", and until that is settled no individual assignment below means much — the
        // rows underneath already show the swap folded in, so the two have to be read together.
        GlobalSwaps()

        Divider(modifier = Modifier.padding(vertical = 8.dp))

        customizableKeys.forEach { retroKey ->
            val inputKey = bindings.keys[retroKey] ?: InputKey(KeyEvent.KEYCODE_UNKNOWN)

            LemuroidSettingsMenuLink(
                title = { Text(text = retroKey.displayName(LocalContext.current)) },
                subtitle = { Text(text = inputKey.displayName()) },
                onClick = {
                    val intent =
                        Intent(context, GamePadBindingActivity::class.java).apply {
                            putExtra(InputBindingUpdater.REQUEST_DEVICE, device)
                            putExtra(InputBindingUpdater.REQUEST_RETRO_KEY, retroKey.keyCode)
                        }
                    context.startActivity(intent)
                },
            )
        }

        bindings.shortcuts.forEach {
            DeviceShortcutBinding(context, device, it)
        }

        // Last, because it undoes everything above it — including the swaps, which is why it is
        // inside this card rather than off in General where it used to sit.
        Divider(modifier = Modifier.padding(vertical = 8.dp))

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.settings_gamepad_title_reset_bindings)) },
            onClick = { askBeforeReset = true },
        )
    }
}

@Composable
private fun DeviceShortcutBinding(
    context: Context,
    device: InputDevice,
    shortcut: GameShortcut,
) {
    LemuroidSettingsMenuLink(
        title = { Text(text = shortcut.type.displayName()) },
        subtitle = { Text(text = shortcut.name) },
        onClick = {
            val intent =
                Intent(context, GamePadShortcutBindingActivity::class.java).apply {
                    putExtra(ShortcutBindingUpdater.REQUEST_DEVICE, device)
                    putExtra(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE, shortcut.type.name)
                }
            context.startActivity(intent)
        },
    )
}

/**
 * The in-game quick swaps, answered once for every game.
 *
 * Same four switches and the same wording as the in-game controls screen, because they are the
 * same question — a pad with no sticks has none in any game, and shoulder buttons that are the
 * wrong way round on the hardware are wrong everywhere. Making that per-game meant re-making it
 * for every ROM; a per-game config still overrides whatever is set here.
 *
 * The scope note leads them rather than hanging off one row, because it governs all four and
 * everything below them.
 */
@Composable
private fun GlobalSwaps() {
    Text(
        text = stringResource(R.string.settings_gamepad_description_global_swap),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
    LemuroidSettingsSwitch(
        state = liveBooleanPreferenceState(R.string.pref_key_global_dpad_left_stick, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_dpad_left_stick)) },
    )
    LemuroidSettingsSwitch(
        state = liveBooleanPreferenceState(R.string.pref_key_global_dpad_right_stick, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_dpad_right_stick)) },
    )
    LemuroidSettingsSwitch(
        state = liveBooleanPreferenceState(R.string.pref_key_global_swap_shoulder_l, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_swap_l)) },
    )
    LemuroidSettingsSwitch(
        state = liveBooleanPreferenceState(R.string.pref_key_global_swap_shoulder_r, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_swap_r)) },
    )
}
