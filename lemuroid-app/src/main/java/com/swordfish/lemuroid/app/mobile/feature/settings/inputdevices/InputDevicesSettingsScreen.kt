package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadBindingActivity
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadShortcutBindingActivity
import com.swordfish.lemuroid.app.shared.input.InputBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState

@Composable
fun InputDevicesSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: InputDevicesSettingsViewModel,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State())
            .value

    // Read top to bottom: what the app itself needs, then which pads count, then — only for the
    // pads that do — how each one is wired.
    //
    // The swaps and the button rows live in the *device's* card rather than in one of their own,
    // which is what makes them disappear together when a pad is switched off. They are global
    // settings shown in a device's card, which would be odd with two pads enabled and is exactly
    // right with one.
    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        GeneralOptionsCategory()
        EnabledDeviceCategory(state)
        state.bindings.forEach { (device, bindings) ->
            DeviceBindingCategory(device, bindings, viewModel)
        }
    }
}

@Composable
private fun DeviceBindingCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
    viewModel: InputDevicesSettingsViewModel,
) {
    val context = LocalContext.current
    val customizableKeys = device.getLemuroidInputDevice().getCustomizableKeys()

    LemuroidCardSettingsGroup(title = { Text(text = device.name) }) {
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
            onClick = { viewModel.resetAllBindings() },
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

/** No heading: a name and a switch say what this is, and a title only pushed the pads further down. */
@Composable
private fun EnabledDeviceCategory(state: InputDevicesSettingsViewModel.State) {
    LemuroidCardSettingsGroup {
        state.devices.forEach { device ->
            LemuroidSettingsSwitch(
                state = booleanPreferenceState(key = device.key, default = device.enabledByDefault),
                title = { Text(text = device.name) },
            )
        }
    }
}

@Composable
private fun GeneralOptionsCategory() {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_general)) }) {
        ClipOnInsetSetting()
    }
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
        text = stringResource(R.string.settings_gamepad_category_swaps),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
    )
    Text(
        text = stringResource(R.string.settings_gamepad_description_global_swap),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
    LemuroidSettingsSwitch(
        state = booleanPreferenceState(R.string.pref_key_global_dpad_left_stick, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_dpad_left_stick)) },
    )
    LemuroidSettingsSwitch(
        state = booleanPreferenceState(R.string.pref_key_global_dpad_right_stick, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_dpad_right_stick)) },
    )
    LemuroidSettingsSwitch(
        state = booleanPreferenceState(R.string.pref_key_global_swap_shoulder_l, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_swap_l)) },
    )
    LemuroidSettingsSwitch(
        state = booleanPreferenceState(R.string.pref_key_global_swap_shoulder_r, false),
        title = { Text(text = stringResource(R.string.game_menu_controls_swap_r)) },
    )
}
