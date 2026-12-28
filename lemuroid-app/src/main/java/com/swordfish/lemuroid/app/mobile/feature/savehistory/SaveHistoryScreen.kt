package com.swordfish.lemuroid.app.mobile.feature.savehistory

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.swordfish.lemuroid.lib.saves.StatesManager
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
                        when (val slot = outcome.slot) {
                            null ->
                                context.getString(
                                    if (outcome.isSent) {
                                        R.string.save_history_restored
                                    } else {
                                        R.string.save_history_restored_here
                                    },
                                    outcome.game.title,
                                )
                            else ->
                                context.getString(
                                    if (outcome.isSent) {
                                        R.string.save_history_state_restored
                                    } else {
                                        R.string.save_history_state_restored_here
                                    },
                                    slot,
                                )
                        }
                }
            context.findActivity()?.displayToast(text, Toast.LENGTH_LONG)
        }
    }

    SaveHistoryContent(
        modifier = modifier,
        state = state,
        onBack = onBack,
        onShow = viewModel::show,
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
    onShow: (slot: Int?) -> Unit,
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
        if (state.hasSlots) SlotChoice(state.slot, onShow)

        if (state.copies.isNotEmpty()) {
            if (!state.isCurrent) {
                OnThePage(
                    stringResource(
                        if (state.slot == null) {
                            R.string.save_history_newer_here
                        } else {
                            R.string.save_history_state_newer_here
                        },
                    ),
                )
            }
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
            state.copies.isEmpty() ->
                OnThePage(
                    if (state.slot == null) {
                        stringResource(R.string.save_history_empty)
                    } else {
                        stringResource(R.string.save_history_state_empty, state.slot)
                    },
                )
            state.hasMore -> PageButton(stringResource(R.string.save_history_more), onLoadMore)
        }
    }

    val game = state.game
    val copy = asking
    if (game != null && copy != null) {
        RestoreQuestion(game, state.slot, copy, onRestore = { onRestore(copy) }, onDismiss = { asking = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotChoice(
    chosen: Int?,
    onShow: (slot: Int?) -> Unit,
) {
    val options = listOf(null) + (1..StatesManager.MAX_STATES)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        options.forEachIndexed { index, slot ->
            val description = slot?.let { stringResource(R.string.game_menu_state, it.toString()) }
            SegmentedButton(
                selected = chosen == slot,
                onClick = { onShow(slot) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                // On the amber, where an unchosen one would otherwise be see-through.
                colors =
                    SegmentedButtonDefaults.colors(
                        inactiveContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                // The tick would leave no room for the words.
                icon = {},
                modifier =
                    Modifier
                        .weight(if (slot == null) IN_GAME_WEIGHT else 1f)
                        .semantics { description?.let { contentDescription = it } },
            ) {
                Text(text = slot?.toString() ?: stringResource(R.string.save_history_in_game_short), maxLines = 1)
            }
        }
    }
}

/** How much wider the first choice is than a number. */
private const val IN_GAME_WEIGHT = 1.8f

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
    val title =
        if (state.slot == null) {
            stringResource(R.string.save_history_in_game)
        } else {
            stringResource(R.string.game_menu_state, state.slot.toString())
        }
    LemuroidCardSettingsGroup(title = { Text(text = title) }) {
        state.copies.forEachIndexed { index, copy ->
            if (index > 0) Divider()
            CopyRow(
                copy = copy,
                picture = state.pictures[copy.commit],
                hasPicture = state.slot != null,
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
    picture: ImageBitmap?,
    /** Whether to keep room for one, so that nothing moves when it arrives. */
    hasPicture: Boolean,
    inUse: Boolean,
    enabled: Boolean,
    onAsk: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (hasPicture) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                picture?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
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
    slot: Int?,
    copy: SavedCopy,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val effect =
        if (slot == null) {
            stringResource(R.string.save_history_question_effect, game.title, formatTime(copy.savedAt))
        } else {
            stringResource(R.string.save_history_state_question_effect, slot, game.title, formatTime(copy.savedAt))
        }
    ConfirmResetDialog(
        title =
            stringResource(
                if (slot == null) R.string.save_history_question else R.string.save_history_state_question,
            ),
        paragraphs =
            listOf(
                effect,
                stringResource(
                    if (slot == null) {
                        R.string.save_history_question_keeps
                    } else {
                        R.string.save_history_state_question_keeps
                    },
                ),
            ),
        action = stringResource(R.string.save_history_restore),
        // Nothing is lost by it, so the button is not red.
        isDestructive = false,
        onConfirm = onRestore,
        onDismiss = onDismiss,
    )
}
