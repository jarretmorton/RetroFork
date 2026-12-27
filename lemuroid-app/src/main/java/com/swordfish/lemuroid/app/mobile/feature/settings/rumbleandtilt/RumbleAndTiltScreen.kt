package com.swordfish.lemuroid.app.mobile.feature.settings.rumbleandtilt

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSlider
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState

/**
 * How the phone answers back: rumble, and how hard it has to be tilted to count.
 *
 * A page rather than the dialog this started as. A dialog has to be dismissed before anything else
 * can be reached, which is the wrong shape for settings you adjust and then judge by feel — and
 * the tilt slider in particular wants a full width to drag along rather than an alert's inset one.
 */
@Composable
fun RumbleAndTiltScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
) {
    LemuroidSettingsPage(
        modifier = modifier.fillMaxSize(),
        title = stringResource(id = R.string.settings_title_rumble_and_tilt),
        onBack = onBack,
    ) {
        LemuroidCardSettingsGroup {
            val rumbleEnabled = booleanPreferenceState(R.string.pref_key_enable_rumble, false)

            LemuroidSettingsSwitch(
                state = rumbleEnabled,
                title = { Text(text = stringResource(id = R.string.settings_title_enable_rumble)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_rumble)) },
            )
            LemuroidSettingsSwitch(
                enabled = rumbleEnabled.value,
                state = booleanPreferenceState(R.string.pref_key_enable_device_rumble, false),
                title = { Text(text = stringResource(id = R.string.settings_title_enable_device_rumble)) },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_enable_device_rumble))
                },
            )
            LemuroidSettingsSlider(
                state =
                    intPreferenceState(
                        key = stringResource(id = R.string.pref_key_tilt_sensitivity_index),
                        default = 6,
                    ),
                steps = 10,
                // No default on this parameter, unlike the switches above it.
                enabled = true,
                valueRange = 0f..10f,
                title = { Text(text = stringResource(R.string.settings_title_tilt_sensitivity)) },
            )
        }
    }
}
