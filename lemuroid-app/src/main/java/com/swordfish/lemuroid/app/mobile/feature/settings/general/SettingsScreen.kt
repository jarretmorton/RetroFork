package com.swordfish.lemuroid.app.mobile.feature.settings.general

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.documentfile.provider.DocumentFile
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.memory.rememberMemoryBooleanSettingState
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.ControllerProbeActivity
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LauncherIcon
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ThemeMode
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.clipOnPadPadding
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberDynamicColour
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberThemeMode
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSlider
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
) {
    val state =
        viewModel.uiState
            .collectAsState(SettingsViewModel.State())
            .value

    val scanInProgress =
        viewModel.directoryScanInProgress
            .collectAsState(false)
            .value

    val indexingInProgress =
        viewModel.indexingInProgress
            .collectAsState(false)
            .value

    LemuroidSettingsPage(modifier = modifier) {
        RomsSettings(
            state = state,
            onChangeFolder = { viewModel.changeLocalStorageFolder() },
            indexingInProgress = indexingInProgress,
            scanInProgress = scanInProgress,
            isSaveSyncSupported = state.isSaveSyncSupported,
            navController = navController,
        )
        VisualSettings()
        InputSettings(navController = navController)
        MiscSettings(
            indexingInProgress = indexingInProgress,
            navController = navController,
        )
    }
}

@Composable
private fun MiscSettings(
    indexingInProgress: Boolean,
    navController: NavController,
) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_misc)) },
    ) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_display_bios_info)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_display_bios_info))
            },
            enabled = !indexingInProgress,
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_diagnostics)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_diagnostics))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_DIAGNOSTICS) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_advanced_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_advanced_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
        )
    }
}

@Composable
private fun InputSettings(navController: NavController) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_input)) },
    ) {
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_haptic_feedback_mode,
                    "press",
                    stringListResource(R.array.pref_key_haptic_feedback_mode_values),
                ),
            title = {
                Text(text = stringResource(id = R.string.settings_title_enable_touch_feedback))
            },
            items = stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_gamepad_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_gamepad_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
        )
        val context = LocalContext.current
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_controller_probe)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_controller_probe))
            },
            // A separate activity rather than a nav route: the probe swallows every key event it
            // can, which would trap the shared navigation host it sits in.
            onClick = { context.startActivity(Intent(context, ControllerProbeActivity::class.java)) },
        )

        // Last in the section, and a dialog rather than a page. These three were buried in
        // Advanced settings, which is where things go when nobody has decided where they belong —
        // they are input settings, so they belong under Input. Small enough that a whole screen
        // would be mostly empty.
        val rumbleAndTiltShown = remember { mutableStateOf(false) }

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_rumble_and_tilt)) },
            onClick = { rumbleAndTiltShown.value = true },
        )

        if (rumbleAndTiltShown.value) {
            RumbleAndTiltDialog(onDismiss = { rumbleAndTiltShown.value = false })
        }
    }
}

@Composable
private fun RumbleAndTiltDialog(onDismiss: () -> Unit) {
    val rumbleEnabled = booleanPreferenceState(R.string.pref_key_enable_rumble, false)

    AlertDialog(
        modifier = Modifier.clipOnPadPadding(),
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(id = R.string.settings_title_rumble_and_tilt)) },
        text = {
            Column {
                LemuroidSettingsSwitch(
                    state = rumbleEnabled,
                    title = { Text(text = stringResource(id = R.string.settings_title_enable_rumble)) },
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.ok))
            }
        },
    )
}

/** Everything that changes how the app or the picture looks. Autosave lives with the saves. */
@Composable
private fun VisualSettings() {
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_visual)) },
    ) {
        LemuroidSettingsSwitch(
            state = immersiveMode,
            title = { Text(text = stringResource(id = R.string.settings_title_immersive_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_immersive_mode)) },
        )
        LemuroidSettingsSwitch(
            state = hdMode,
            title = { Text(text = stringResource(id = R.string.settings_title_hd_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_mode)) },
        )
        LemuroidSettingsSlider(
            enabled = hdMode.value,
            state =
                intPreferenceState(
                    key = stringResource(id = R.string.pref_key_hd_mode_quality),
                    default = 2,
                ),
            steps = 1,
            valueRange = 0f..2f,
            title = { Text(text = stringResource(R.string.settings_title_hd_quality)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_quality)) },
        )
        LemuroidSettingsList(
            enabled = !hdMode.value,
            state =
                indexPreferenceState(
                    R.string.pref_key_shader_filter,
                    "auto",
                    stringListResource(R.array.pref_key_shader_filter_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.display_filter)) },
            items = stringListResource(R.array.pref_key_shader_filter_display_names),
        )
        ThemeSetting()
        DynamicColourSetting()
        LauncherIconSetting()
    }
}

/**
 * Light, dark, or follow the phone.
 *
 * Separate from the app icon on purpose. They are a matched pair by design, not by rule, and
 * someone may well want a light icon over a dark app.
 */
@Composable
private fun ThemeSetting() {
    val mode = rememberThemeMode()
    val state = rememberMemoryIntSettingState(ThemeMode.entries.indexOf(mode.value))

    LemuroidSettingsList(
        state = state,
        title = { Text(text = stringResource(id = R.string.settings_title_theme)) },
        items = stringListResource(R.array.theme_mode_display_names),
        onItemSelected = { index, _ -> mode.value = ThemeMode.entries[index] },
    )
}

/**
 * Hand the palette to Android's wallpaper colours instead of the app's amber.
 *
 * Hidden below Android 12, where there is nothing to derive a palette from and the switch would
 * be a control that does nothing.
 */
@Composable
private fun DynamicColourSetting() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

    val dynamicColour = rememberDynamicColour()

    LemuroidSettingsSwitch(
        state = rememberMemoryBooleanSettingState(dynamicColour.value),
        title = { Text(text = stringResource(id = R.string.settings_title_dynamic_colour)) },
        subtitle = { Text(text = stringResource(id = R.string.settings_description_dynamic_colour)) },
        onCheckedChange = { dynamicColour.value = it },
    )
}

/**
 * Which of the two launcher icons to show.
 *
 * Not backed by a preference: the enabled `activity-alias` *is* the state, so reading it back is
 * the only way to be sure the setting and the home screen agree. A stored value could drift after
 * a reinstall or a backup restore and then quietly lie about what is on the launcher.
 */
@Composable
private fun LauncherIconSetting() {
    val context = LocalContext.current
    val state = rememberMemoryIntSettingState(LauncherIcon.entries.indexOf(LauncherIcon.current(context)))

    LemuroidSettingsList(
        state = state,
        title = { Text(text = stringResource(id = R.string.settings_title_launcher_icon)) },
        items = stringListResource(R.array.launcher_icon_display_names),
        onItemSelected = { index, _ -> LauncherIcon.apply(context, LauncherIcon.entries[index]) },
    )
}

/**
 * Where the games live and where their saves go — the two halves of the same question, so they
 * share a section rather than sitting a page apart.
 */
@Composable
private fun RomsSettings(
    state: SettingsViewModel.State,
    onChangeFolder: () -> Unit,
    indexingInProgress: Boolean,
    scanInProgress: Boolean,
    isSaveSyncSupported: Boolean,
    navController: NavController,
) {
    val context = LocalContext.current

    val currentDirectory = state.currentDirectory
    val emptyDirectory = stringResource(R.string.none)

    val currentDirectoryName =
        remember(state.currentDirectory) {
            runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(currentDirectory))?.name
            }.getOrNull() ?: emptyDirectory
        }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(id = R.string.roms)) }) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.directory)) },
            subtitle = { Text(text = currentDirectoryName) },
            onClick = { onChangeFolder() },
            enabled = !indexingInProgress,
        )
        if (scanInProgress) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.stop)) },
                onClick = { LibraryIndexScheduler.cancelLibrarySync(context) },
            )
        } else {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.rescan)) },
                onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                enabled = !indexingInProgress,
            )
        }
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_autosave, true),
            title = { Text(text = stringResource(id = R.string.settings_title_enable_autosave)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_autosave)) },
        )
        if (isSaveSyncSupported) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.settings_title_save_sync)) },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_save_sync))
                },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVE_SYNC) },
            )
        }
    }
}
