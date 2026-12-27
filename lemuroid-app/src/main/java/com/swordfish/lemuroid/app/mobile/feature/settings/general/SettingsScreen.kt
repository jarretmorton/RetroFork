package com.swordfish.lemuroid.app.mobile.feature.settings.general

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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

    SettingsContent(
        modifier = modifier,
        state = state,
        scanInProgress = scanInProgress,
        indexingInProgress = indexingInProgress,
        onChangeFolder = { viewModel.changeLocalStorageFolder() },
        navController = navController,
    )
}

@Composable
internal fun SettingsContent(
    modifier: Modifier = Modifier,
    state: SettingsViewModel.State,
    scanInProgress: Boolean,
    indexingInProgress: Boolean,
    onChangeFolder: () -> Unit,
    navController: NavController,
) {
    LemuroidSettingsPage(
        modifier = modifier,
        title = stringResource(id = R.string.title_settings),
    ) {
        AppearanceSettings()
        RomsSettings(
            state = state,
            onChangeFolder = onChangeFolder,
            indexingInProgress = indexingInProgress,
            scanInProgress = scanInProgress,
            isSaveSyncSupported = state.isSaveSyncSupported,
            navController = navController,
        )
        PictureSettings()
        InputSettings(navController = navController)
        SystemSettings(
            indexingInProgress = indexingInProgress,
            navController = navController,
        )
        AboutSettings()
    }
}

@Composable
private fun SystemSettings(
    indexingInProgress: Boolean,
    navController: NavController,
) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_system)) },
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

        // Last in the section. These were buried in Advanced settings, which is where things go
        // when nobody has decided where they belong — they are input settings, so they belong
        // under Input.
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_rumble_and_tilt)) },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_RUMBLE_AND_TILT) },
        )
    }
}

/** Everything that changes how a game looks. Autosave lives with the saves. */
@Composable
private fun PictureSettings() {
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_picture)) },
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
    }
}

/** How the app itself looks. First on the page, as it is in every app of the family. */
@Composable
private fun AppearanceSettings() {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_appearance)) },
    ) {
        ThemeSetting()
        DynamicColourSetting()
        LauncherIconSetting()
    }
}

/**
 * Light, dark, or follow the phone, in the order every app of the family has them.
 *
 * Separate from the app icon on purpose. They are a matched pair by design, not by rule, and
 * someone may well want a light icon over a dark app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSetting() {
    val mode = rememberThemeMode()
    val options =
        listOf(
            ThemeMode.LIGHT to R.string.theme_light,
            ThemeMode.DARK to R.string.theme_dark,
            ThemeMode.SYSTEM to R.string.theme_system,
        )

    Column(modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (option, name) ->
                SegmentedButton(
                    selected = mode.value == option,
                    onClick = { mode.value = option },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) {
                    Text(text = stringResource(id = name), maxLines = 1)
                }
            }
        }
        Text(
            text = stringResource(id = R.string.settings_description_theme),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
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
