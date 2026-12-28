package com.swordfish.lemuroid.app.mobile.feature.settings.savesync

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.storage.memory.rememberMemoryBooleanSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ConfirmResetDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.clipOnPadPadding
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncEngine
import com.swordfish.lemuroid.lib.savesync.github.SaveSyncChoice
import com.swordfish.lemuroid.lib.storage.EmulationTreePaths
import timber.log.Timber
import java.text.DateFormat
import java.util.Date

private const val NEW_TOKEN_URL = "https://github.com/settings/personal-access-tokens/new"

/** Past this many the card would push the rest of the page away. All of them are in the repo. */
private const val CONFLICTS_SHOWN = 5

/** What the cards can ask for, so that they can be drawn without anything behind them. */
internal class GitHubSyncActions(
    val onSyncNow: () -> Unit = {},
    val onAutomaticChange: (Boolean) -> Unit = {},
    val onIncludeStatesChange: (Boolean) -> Unit = {},
    val onFormChange: (GitHubSyncViewModel.Form) -> Unit = {},
    val onSave: () -> Unit = {},
    val onTest: () -> Unit = {},
    val onForgetToken: () -> Unit = {},
    val onDisconnect: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SyncChoiceCard(
    choice: SaveSyncChoice,
    /** Null when this build has no sign-in of its own. */
    accountName: String?,
    onChoose: (SaveSyncChoice) -> Unit,
) {
    val options =
        listOfNotNull(
            SaveSyncChoice.GITHUB to stringResource(R.string.save_sync_choice_github),
            accountName?.let { SaveSyncChoice.ACCOUNT to it },
            SaveSyncChoice.OFF to stringResource(R.string.save_sync_choice_off),
        )

    LemuroidCardSettingsGroup {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = stringResource(R.string.save_sync_choice), style = MaterialTheme.typography.bodyLarge)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, (option, name) ->
                    SegmentedButton(
                        selected = choice == option,
                        onClick = { if (choice != option) onChoose(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    ) {
                        Text(text = name, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GitHubSyncContent(
    state: GitHubSyncViewModel.State,
    form: GitHubSyncViewModel.Form,
    message: GitHubSyncViewModel.Message?,
    isTesting: Boolean,
    actions: GitHubSyncActions,
) {
    val settings = state.settings

    StatusCard(state, onSyncNow = actions.onSyncNow)

    LemuroidCardSettingsGroup {
        LemuroidSettingsSwitch(
            state = rememberMemoryBooleanSettingState(settings.automatic),
            title = { Text(text = stringResource(R.string.github_sync_automatic)) },
            subtitle = { Text(text = stringResource(R.string.github_sync_automatic_description)) },
            onCheckedChange = actions.onAutomaticChange,
        )
        LemuroidSettingsSwitch(
            state = rememberMemoryBooleanSettingState(settings.includeStates),
            title = { Text(text = stringResource(R.string.github_sync_include_states)) },
            subtitle = { Text(text = stringResource(R.string.github_sync_include_latest_states_description)) },
            onCheckedChange = actions.onIncludeStatesChange,
        )
    }

    DetailsCard(form, message, isTesting, settings.hasToken, actions)
    TokenHelpCard()
    if (settings.details.repository.isNotEmpty()) DisconnectCard(actions.onDisconnect)
}

@Composable
private fun StatusCard(
    state: GitHubSyncViewModel.State,
    onSyncNow: () -> Unit,
) {
    val lastSync = state.settings.lastSync
    val problem = lastSync.problem
    val syncedAt = lastSync.completedAt?.let { formatTime(it) }

    LemuroidCardSettingsGroup {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                !state.settings.isConfigured ->
                    Status(R.string.github_status_not_set_up, stringResource(R.string.github_status_not_set_up_detail))
                state.isSyncing -> Status(R.string.github_status_syncing, "")
                problem != null -> {
                    Status(R.string.github_status_failed, stringResource(problemText(problem)), isError = true)
                    syncedAt?.let { Quiet(stringResource(R.string.github_status_last_good, it)) }
                }
                syncedAt != null ->
                    Status(R.string.github_status_up_to_date, stringResource(R.string.github_status_synced, syncedAt))
                else -> Status(R.string.github_status_ready, stringResource(R.string.github_status_ready_detail))
            }
            lastSync.conflicts.take(CONFLICTS_SHOWN).forEach { Quiet(conflictText(it)) }
            val hidden = lastSync.conflicts.size - CONFLICTS_SHOWN
            if (hidden > 0) Quiet(pluralStringResource(R.plurals.github_conflicts_more, hidden, hidden))

            Button(onClick = onSyncNow, enabled = state.settings.isConfigured && !state.isSyncing) {
                Text(text = stringResource(R.string.github_sync_now))
            }
        }
    }
}

@Composable
private fun Status(
    title: Int,
    detail: String,
    isError: Boolean = false,
) {
    val colour = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Text(
        text =
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colour)) { append(stringResource(title)) }
                append(" $detail")
            },
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun Quiet(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Saves have a history to look at in the app, a layout's is in the repo, and a state has none. */
@Composable
private fun conflictText(conflict: GitHubSyncEngine.Conflict): String {
    val isSave = conflict.path.startsWith("${EmulationTreePaths.SAVES}/")
    val name = conflict.path.substringAfterLast("/").substringBeforeLast(".")
    val device = conflict.usedDevice
    val isState = conflict.path.startsWith("${EmulationTreePaths.STATES}/")
    // `Star Racer.z64.slot1`
    val slot = conflict.path.substringAfterLast(".slot")
    val game = name.substringBeforeLast(".")
    return when {
        isState && device == null -> stringResource(R.string.github_conflict_slot, slot, game)
        isState -> stringResource(R.string.github_conflict_slot_from, slot, game, device.orEmpty())
        !isSave -> stringResource(R.string.github_conflict_layout, name)
        device == null -> stringResource(R.string.github_conflict_save, name)
        else -> stringResource(R.string.github_conflict_save_from, name, device)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsCard(
    form: GitHubSyncViewModel.Form,
    message: GitHubSyncViewModel.Message?,
    isTesting: Boolean,
    hasToken: Boolean,
    actions: GitHubSyncActions,
) {
    var forgetting by remember { mutableStateOf(false) }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.github_sync)) }) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Quiet(stringResource(R.string.github_sync_description_with_states))

            Field(R.string.github_sync_repository, form.repository, R.string.github_sync_repository_example) {
                actions.onFormChange(form.copy(repository = it))
            }
            Field(R.string.github_sync_branch, form.branch, R.string.github_sync_branch_example) {
                actions.onFormChange(form.copy(branch = it))
            }
            TokenField(form.token) { actions.onFormChange(form.copy(token = it)) }
            ExpiryField(form.tokenExpires) { actions.onFormChange(form.copy(tokenExpires = it)) }
            Field(
                name = R.string.github_sync_device,
                value = form.device,
                example = R.string.github_sync_default_device,
                help = stringResource(R.string.github_sync_device_description),
            ) {
                actions.onFormChange(form.copy(device = it))
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val padding = PaddingValues(horizontal = 14.dp)
                Button(onClick = actions.onSave, enabled = !isTesting, contentPadding = padding) {
                    Text(text = stringResource(R.string.github_sync_save), maxLines = 1)
                }
                OutlinedButton(onClick = actions.onTest, enabled = !isTesting, contentPadding = padding) {
                    Text(text = stringResource(R.string.github_sync_test), maxLines = 1)
                }
                val red = MaterialTheme.colorScheme.error
                OutlinedButton(
                    onClick = { forgetting = true },
                    enabled = !isTesting && hasToken,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = red),
                    contentPadding = padding,
                ) {
                    Text(text = stringResource(R.string.github_sync_forget_token), maxLines = 1)
                }
            }

            message?.let {
                Text(
                    text = it.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }

    if (forgetting) {
        ConfirmResetDialog(
            title = stringResource(R.string.github_sync_forget_question),
            paragraphs = listOf(stringResource(R.string.github_sync_forget_explanation)),
            action = stringResource(R.string.github_sync_forget),
            onConfirm = actions.onForgetToken,
            onDismiss = { forgetting = false },
        )
    }
}

@Composable
private fun Field(
    name: Int,
    value: String,
    example: Int,
    help: String? = null,
    onChange: (String) -> Unit,
) {
    Labelled(name, help) { label ->
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text(text = stringResource(example), style = MaterialTheme.typography.bodyMedium) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            keyboardOptions = KeyboardOptions(autoCorrect = false),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

@Composable
private fun TokenField(
    value: String,
    onChange: (String) -> Unit,
) {
    var shown by remember { mutableStateOf(false) }

    Labelled(R.string.github_sync_token) { label ->
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text(text = "$TOKEN_PREFIX…", style = MaterialTheme.typography.bodyMedium) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            // Also keeps the keyboard from learning it.
            keyboardOptions = KeyboardOptions(autoCorrect = false, keyboardType = KeyboardType.Password),
            trailingIcon = {
                TextButton(onClick = { shown = !shown }) {
                    Text(text = stringResource(if (shown) R.string.github_token_hide else R.string.github_token_show))
                }
            },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

@Composable
private fun ExpiryField(
    value: Long?,
    onChange: (Long) -> Unit,
) {
    var choosing by remember { mutableStateOf(false) }

    Labelled(R.string.github_token_expires_on, tokenExpiryText(value)) { label ->
        Surface(
            onClick = { choosing = true },
            shape = MaterialTheme.shapes.extraSmall,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        ) {
            Text(
                text = value?.let { formatDay(it) } ?: stringResource(R.string.github_token_choose_date),
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (value == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                modifier = Modifier.heightIn(min = 56.dp).wrapContentHeight().padding(horizontal = 16.dp),
            )
        }
    }

    if (choosing) ExpiryDialog(value, onChange, onDismiss = { choosing = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryDialog(
    value: Long?,
    onChange: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = value)

    DatePickerDialog(
        modifier = Modifier.clipOnPadPadding(),
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let(onChange)
                    onDismiss()
                },
            ) {
                Text(text = stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun Labelled(
    name: Int,
    help: String? = null,
    field: @Composable (label: String) -> Unit,
) {
    val label = stringResource(name)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        field(label)
        help?.let { Quiet(it) }
    }
}

@Composable
private fun TokenHelpCard() {
    var open by rememberSaveable { mutableStateOf(false) }
    val description = stringResource(if (open) R.string.about_open else R.string.about_closed)

    LemuroidCardSettingsGroup(modifier = Modifier.semantics { stateDescription = description }) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.github_token_help)) },
            action = {
                Icon(
                    imageVector = if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                )
            },
            onClick = { open = !open },
        )
        AnimatedVisibility(visible = open) {
            TokenHelp()
        }
    }
}

@Composable
internal fun TokenHelp() {
    val uriHandler = LocalUriHandler.current

    Column {
        Divider()
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stringArrayResource(R.array.github_token_steps).forEachIndexed { index, step ->
                Quiet("${index + 1}. $step")
            }
            OutlinedButton(
                onClick = {
                    runCatching { uriHandler.openUri(NEW_TOKEN_URL) }
                        .onFailure { Timber.w(it, "Nothing on this device opens a web page") }
                },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text(text = stringResource(R.string.github_token_open_page))
            }
        }
    }
}

@Composable
private fun DisconnectCard(onDisconnect: () -> Unit) {
    var asking by remember { mutableStateOf(false) }

    LemuroidCardSettingsGroup {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.github_sync_disconnect)) },
            subtitle = { Text(text = stringResource(R.string.github_sync_disconnect_description)) },
            onClick = { asking = true },
        )
    }

    if (asking) {
        ConfirmResetDialog(
            title = stringResource(R.string.github_sync_disconnect_question),
            paragraphs =
                listOf(
                    stringResource(R.string.github_sync_disconnect_explanation),
                    stringResource(R.string.github_sync_disconnect_keeps),
                ),
            action = stringResource(R.string.github_sync_disconnect),
            onConfirm = onDisconnect,
            onDismiss = { asking = false },
        )
    }
}

internal fun formatTime(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))
