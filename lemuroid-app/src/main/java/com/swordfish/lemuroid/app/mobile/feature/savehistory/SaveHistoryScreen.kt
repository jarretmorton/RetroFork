package com.swordfish.lemuroid.app.mobile.feature.savehistory

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.formatTime
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.problemText
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ConfirmResetDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.IconScreen
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.RetroForkIcons
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.findActivity
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.savesync.github.SavedCopy

@Composable
fun SaveHistoryScreen(
    modifier: Modifier = Modifier,
    viewModel: SaveHistoryViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.outcomes.collect { outcome ->
            val text =
                when (outcome) {
                    is SaveHistoryViewModel.Outcome.NotRestored ->
                        context.getString(
                            R.string.save_history_not_restored,
                            context.getString(problemText(outcome.problem)),
                        )
                    is SaveHistoryViewModel.Outcome.NotDeleted ->
                        context.getString(
                            R.string.save_history_not_deleted,
                            context.getString(problemText(outcome.problem)),
                        )
                    SaveHistoryViewModel.Outcome.Deleted -> context.getString(R.string.save_history_deleted)
                    is SaveHistoryViewModel.Outcome.Restored ->
                        context.getString(
                            if (outcome.isSent) R.string.save_history_restored else R.string.save_history_restored_here,
                            outcome.game.title,
                        )
                }
            context.findActivity()?.displayToast(text, Toast.LENGTH_LONG)
        }
    }

    SaveHistoryContent(
        modifier = modifier,
        state = state,
        onBack = onBack,
        onRestore = viewModel::restore,
        onDelete = viewModel::delete,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
    )
}

@Composable
internal fun SaveHistoryContent(
    modifier: Modifier = Modifier,
    state: SaveHistoryViewModel.State,
    onBack: () -> Unit,
    onRestore: (SavedCopy) -> Unit,
    onDelete: (SavedCopy) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    var toRestore by remember { mutableStateOf<SavedCopy?>(null) }
    var toDelete by remember { mutableStateOf<SavedCopy?>(null) }

    LemuroidSettingsPage(
        modifier = modifier,
        title = stringResource(R.string.save_history),
        backLabel = stringResource(R.string.back_to_library),
        onBack = onBack,
    ) {
        state.game?.let { GameName(it) }

        if (state.copies.isNotEmpty()) {
            if (!state.isCurrent) OnThePage(stringResource(R.string.save_history_newer_here))
            CopiesCard(state, onRestore = { toRestore = it }, onDelete = { toDelete = it })
        }

        when {
            state.isLoading || state.isWorking ->
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            state.problem != null -> {
                OnThePage(stringResource(problemText(state.problem)))
                PageButton(stringResource(R.string.save_history_retry), onRetry)
            }
            state.copies.isEmpty() -> OnThePage(stringResource(R.string.save_history_empty))
            state.hasMore -> PageButton(stringResource(R.string.save_history_more), onLoadMore)
        }
    }

    val game = state.game
    if (game != null) {
        toRestore?.let { copy ->
            RestoreQuestion(game, copy, onRestore = { onRestore(copy) }, onDismiss = { toRestore = null })
        }
        toDelete?.let { copy ->
            DeleteQuestion(game, copy, onDelete = { onDelete(copy) }, onDismiss = { toDelete = null })
        }
    }
}

@Composable
private fun GameName(game: Game) {
    val system = runCatching { GameSystem.findById(game.systemId).shortTitleResId }.getOrNull()
    OnThePage(if (system == null) game.title else "${game.title} · ${stringResource(system)}")
}

/** On the amber itself, where the theme's own text colours do not belong. */
@Composable
private fun OnThePage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = IconScreen.onScreenColour(),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun PageButton(
    text: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun CopiesCard(
    state: SaveHistoryViewModel.State,
    onRestore: (SavedCopy) -> Unit,
    onDelete: (SavedCopy) -> Unit,
) {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.save_history_in_game)) }) {
        state.copies.forEachIndexed { index, copy ->
            if (index > 0) Divider()
            CopyRow(
                copy = copy,
                inUse = index == 0 && state.isCurrent,
                enabled = !state.isLoading && !state.isWorking,
                onRestore = { onRestore(copy) },
                // The newest is what the devices sync, whether or not this one has it.
                onDelete = if (index > 0) ({ onDelete(copy) }) else null,
            )
        }
    }
}

@Composable
private fun CopyRow(
    copy: SavedCopy,
    inUse: Boolean,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                // The trash has room around it already, and the date needs the width to stay on one line.
                .padding(start = 16.dp, end = if (onDelete != null) 4.dp else 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = formatTime(copy.savedAt), style = MaterialTheme.typography.bodyLarge)
            val device = copy.device ?: stringResource(R.string.save_history_outside)
            Text(
                text = if (copy.restored) stringResource(R.string.save_history_restored_on, device) else device,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (inUse) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                Text(
                    text = stringResource(R.string.save_history_in_use),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        } else {
            OutlinedButton(onClick = onRestore, enabled = enabled) {
                Text(text = stringResource(R.string.save_history_restore))
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(
                    imageVector = RetroForkIcons.Trash,
                    contentDescription = stringResource(R.string.save_history_delete_from, formatTime(copy.savedAt)),
                    tint = if (enabled) MaterialTheme.colorScheme.error else LocalContentColor.current,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun RestoreQuestion(
    game: Game,
    copy: SavedCopy,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmResetDialog(
        title = stringResource(R.string.save_history_question),
        paragraphs =
            listOf(
                stringResource(R.string.save_history_question_effect, game.title, formatTime(copy.savedAt)),
                stringResource(R.string.save_history_question_keeps),
            ),
        action = stringResource(R.string.save_history_restore),
        // Nothing is lost by it, so the button is not red.
        isDestructive = false,
        onConfirm = onRestore,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun DeleteQuestion(
    game: Game,
    copy: SavedCopy,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmResetDialog(
        title = stringResource(R.string.save_history_delete_question),
        paragraphs =
            listOf(
                stringResource(R.string.save_history_delete_effect, game.title, formatTime(copy.savedAt)),
                stringResource(R.string.save_history_delete_keeps),
            ),
        action = stringResource(R.string.save_history_delete),
        onConfirm = onDelete,
        onDismiss = onDismiss,
    )
}
