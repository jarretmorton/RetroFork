package com.swordfish.lemuroid.app.mobile.feature.settings.savesync

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.savesync.SaveSyncWork
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsListMultiSelect
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.stringsSetPreferenceState
import com.swordfish.lemuroid.lib.savesync.github.SaveSyncChoice

@Composable
fun SaveSyncSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SaveSyncSettingsViewModel,
    gitHubViewModel: GitHubSyncViewModel,
    onBack: () -> Unit,
) {
    // Sign-in happens in a separate activity, so this screen has to re-read its state on the way
    // back — otherwise a successful connection still reads "tap to connect".
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refresh()
        }
    }

    val accountState = viewModel.uiState.collectAsState().value
    val gitHubState = gitHubViewModel.state.collectAsState().value

    LemuroidSettingsPage(
        modifier = modifier.fillMaxSize(),
        title = stringResource(id = R.string.save_sync_title),
        onBack = onBack,
    ) {
        // Read from storage, so for a moment there is nothing to say.
        if (gitHubState == null) return@LemuroidSettingsPage

        SyncChoiceCard(
            choice = gitHubState.choice,
            accountName = viewModel.accountName,
            onChoose = gitHubViewModel::choose,
        )
        when (gitHubState.choice) {
            SaveSyncChoice.GITHUB ->
                GitHubSyncContent(
                    state = gitHubState,
                    form = gitHubViewModel.form,
                    message = gitHubViewModel.message,
                    isTesting = gitHubViewModel.isTesting,
                    actions =
                        GitHubSyncActions(
                            onSyncNow = gitHubViewModel::syncNow,
                            onAutomaticChange = gitHubViewModel::setAutomatic,
                            onIncludeStatesChange = gitHubViewModel::setIncludeStates,
                            onFormChange = { gitHubViewModel.form = it },
                            onSave = gitHubViewModel::save,
                            onTest = gitHubViewModel::testConnection,
                            onForgetToken = gitHubViewModel::forgetToken,
                            onDisconnect = gitHubViewModel::disconnect,
                        ),
                )
            SaveSyncChoice.ACCOUNT -> AccountSyncContent(accountState, gitHubState.isSyncing)
            SaveSyncChoice.OFF -> Unit
        }
    }
}

/** The sync with the build's own sign-in, which is OneDrive here. */
@Composable
internal fun AccountSyncContent(
    saveSyncState: SaveSyncSettingsViewModel.State,
    isSyncInProgress: Boolean,
) {
    val context = LocalContext.current

    LemuroidCardSettingsGroup {
        LemuroidSettingsMenuLink(
            title = {
                Text(
                    text =
                        stringResource(
                            id = R.string.settings_save_sync_configure,
                            saveSyncState.provider,
                        ),
                )
            },
            subtitle = { Text(text = saveSyncState.configInfo) },
            enabled = !isSyncInProgress,
            onClick = { context.startActivity(Intent(context, saveSyncState.settingsActivity)) },
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_save_sync_enable, default = false),
            title = { Text(text = stringResource(id = R.string.settings_save_sync_include_saves)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id = R.string.settings_save_sync_include_saves_description,
                            saveSyncState.savesSpace,
                        ),
                )
            },
            enabled = saveSyncState.isConfigured && !isSyncInProgress,
        )
        LemuroidSettingsListMultiSelect(
            state =
                stringsSetPreferenceState(
                    stringResource(R.string.pref_key_save_sync_cores),
                    emptySet(),
                ),
            title = { Text(text = stringResource(id = R.string.settings_save_sync_include_states)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_save_sync_include_states_description)) },
            entryValues = saveSyncState.coreNames,
            entries = saveSyncState.coreVisibleNames,
            enabled = saveSyncState.isConfigured && !isSyncInProgress,
            confirmButton = stringResource(id = R.string.ok),
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_save_sync_auto, default = false),
            title = { Text(text = stringResource(id = R.string.settings_save_sync_enable_auto)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_save_sync_enable_auto_description)) },
            enabled = saveSyncState.isConfigured && !isSyncInProgress,
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_save_sync_refresh)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id = R.string.settings_save_sync_refresh_description,
                            saveSyncState.lastSyncInfo,
                        ),
                )
            },
            enabled = saveSyncState.isConfigured && !isSyncInProgress,
            onClick = { SaveSyncWork.enqueueManualWork(context) },
        )
    }
}
