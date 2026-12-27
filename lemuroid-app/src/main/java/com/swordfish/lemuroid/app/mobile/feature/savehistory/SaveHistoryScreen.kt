package com.swordfish.lemuroid.app.mobile.feature.savehistory

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Divider
import androidx.compose.material3.LinearProgressIndicator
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
                    is SaveHistoryViewModel.Outcome.Failed ->
                        context.getString(
                            R.string.save_history_not_restored,
                            context.getString(problemText(outcome.problem)),
                        )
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
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    var asking by remember { mutableStateOf<SavedCopy?>(null) }

    LemuroidSettingsPage(
        modifier = modifier,
        title = stringResource(R.string.save_history),
        backLabel = stringResource(R.string.back_to_library),
        onBack = onBack,
    ) {
        state.game?.let { GameName(it) }

        if (state.copies.isNotEmpty()) {
            if (!state.isCurrent) OnThePage(stringResource(R.string.save_history_newer_here))
            CopiesCard(state, onAsk = { asking = it })
        }

        when {
            state.isLoading || state.isRestoring ->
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
    val copy = asking
    if (game != null && copy != null) {
        RestoreQuestion(game, copy, onRestore = { onRestore(copy) }, onDismiss = { asking = null })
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
    onAsk: (SavedCopy) -> Unit,
) {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.save_history_in_game)) }) {
        state.copies.forEachIndexed { index, copy ->
            if (index > 0) Divider()
            CopyRow(
                copy = copy,
                inUse = index == 0 && state.isCurrent,
                enabled = !state.isLoading && !state.isRestoring,
                onAsk = { onAsk(copy) },
            )
        }
    }
}

@Composable
private fun CopyRow(
    copy: SavedCopy,
    inUse: Boolean,
    enabled: Boolean,
    onAsk: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
            OutlinedButton(onClick = onAsk, enabled = enabled) {
                Text(text = stringResource(R.string.save_history_restore))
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
