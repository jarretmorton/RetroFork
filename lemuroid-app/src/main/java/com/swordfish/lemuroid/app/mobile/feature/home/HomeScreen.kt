package com.swordfish.lemuroid.app.mobile.feature.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ForkMark
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.IconScreen
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberEdgeSnapFlingBehavior
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.common.displayDetailsSettingsScreen
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.SaveMarks
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext

    ComposableLifecycle { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> {
                viewModel.updatePermissions(applicationContext)
                viewModel.refreshSaveMarks()
            }
            else -> { }
        }
    }

    val permissionsLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { isGranted: Boolean ->
            if (!isGranted) {
                context.displayDetailsSettingsScreen()
            }
        }

    val state = viewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    val saveMarks = viewModel.saveMarks.collectAsState()
    HomeScreen(
        modifier,
        state.value,
        saveMarks.value,
        onGameClick,
        onGameLongClick,
        {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return@HomeScreen
            }

            permissionsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        { permissionsLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        { viewModel.changeLocalStorageFolder(context) },
        { viewModel.requestStorageAccess(context) },
    ) // TODO COMPOSE We need to understand what's going to happen here.
}

@Composable
internal fun HomeScreen(
    modifier: Modifier = Modifier,
    state: HomeViewModel.UIState,
    saveMarks: Map<Int, SaveMarks>,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onEnableNotificationsClicked: () -> Unit,
    onEnableMicrophoneClicked: () -> Unit,
    onSetDirectoryClicked: () -> Unit,
    onGrantStorageAccessClicked: () -> Unit,
) {
    // A LazyColumn rather than a scrolling Column so the sections are addressable items, which is
    // what makes snapping possible: with a clip-on pad the screen is short enough that a row would
    // otherwise sit half-visible below the one above it.
    //
    // Snapping to the edge you are travelling towards rather than always to the same one. See
    // rememberEdgeSnapFlingBehavior; the short version is that Foundation's own snapping left the
    // row you were chasing half off the bottom of the screen on the way down.
    val listState = rememberLazyListState()

    // Amber, because the icon is a handheld and this is its screen: the bars keep the colour of
    // the device's body and the content takes the colour of the display set into it. See
    // IconScreen for how light that amber ended up and why.
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(IconScreen.brush()),
    ) {
        // Fixed, so the rows slide over it. That is the whole point of a single large mark rather
        // than a texture: standing still while the library scrolls is what lets it be read.
        ForkMark(modifier = Modifier.align(Alignment.Center))

        LazyColumn(
            state = listState,
            flingBehavior = rememberEdgeSnapFlingBehavior(listState),
            modifier = Modifier.padding(top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Emitted only when they have something to say. Each of these used to be an unconditional
            // item wrapping an AnimatedVisibility, and a hidden card still counted as an item: the
            // column's 16dp `spacedBy` fired between all five of them, so with nothing to report the
            // library opened on about 100dp of blank cream above Favorites.
            if (state.showNoStorageAccessCard) {
                item {
                    HomeNotification(
                        titleId = R.string.home_storage_access_title,
                        messageId = R.string.home_storage_access_message,
                        actionId = R.string.home_storage_access_action,
                        onAction = onGrantStorageAccessClicked,
                    )
                }
            }
            if (state.showNoNotificationPermissionCard) {
                item {
                    HomeNotification(
                        titleId = R.string.home_notification_title,
                        messageId = R.string.home_notification_message,
                        actionId = R.string.home_notification_action,
                        onAction = onEnableNotificationsClicked,
                    )
                }
            }
            // A bare button rather than the titled card the others get. With no games there is
            // nothing under it, so the card sat squarely over the fork and the two fought; the
            // button clears it and reads as one thing to do rather than a notice to read.
            if (state.showNoGamesCard) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Its own colours, not the theme's. An OutlinedButton takes its label from
                        // `primary` and its ring from `outline`, and on this amber that is a
                        // washed-out amber label inside an invisible grey ring — worse in dark,
                        // where `primary` is a *bright* amber on a mid one. Same near-black the
                        // section titles use, so the one thing to do on an empty screen is the
                        // clearest thing on it.
                        val onScreen = IconScreen.onScreenColour()
                        OutlinedButton(
                            onClick = onSetDirectoryClicked,
                            enabled = !state.indexInProgress,
                            colors =
                                ButtonDefaults.outlinedButtonColors(
                                    contentColor = onScreen,
                                    disabledContentColor = onScreen.copy(alpha = 0.38f),
                                ),
                            border = BorderStroke(1.dp, onScreen.copy(alpha = 0.5f)),
                        ) {
                            Text(stringResource(id = R.string.home_empty_action))
                        }
                    }
                }
            }
            if (state.showNoMicrophonePermissionCard) {
                item {
                    HomeNotification(
                        titleId = R.string.home_microphone_title,
                        messageId = R.string.home_microphone_message,
                        actionId = R.string.home_microphone_action,
                        onAction = onEnableMicrophoneClicked,
                    )
                }
            }
            // Same reason these are conditional: an empty shelf is a zero-height item, and the column
            // would still put 16dp under it.
            if (state.favoritesGames.isNotEmpty()) {
                item {
                    HomeRow(
                        stringResource(id = R.string.favorites),
                        state.favoritesGames,
                        saveMarks,
                        onGameClicked,
                        onGameLongClick,
                    )
                }
            }
            if (state.recentGames.isNotEmpty()) {
                item {
                    HomeRow(
                        stringResource(id = R.string.recent),
                        state.recentGames,
                        saveMarks,
                        onGameClicked,
                        onGameLongClick,
                    )
                }
            }
            // The whole library, one row per system, oldest console first. This is what the Systems tab
            // and its grid became: the games are here rather than two taps away, and the two shelves
            // above are the shortcuts to the ones you actually want.
            items(state.systemRows, key = { it.id }) { row ->
                HomeRow(
                    row.title,
                    row.games,
                    saveMarks,
                    onGameClicked,
                    onGameLongClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeRow(
    title: String,
    games: List<Game>,
    saveMarks: Map<Int, SaveMarks>,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    if (games.isEmpty()) {
        return
    }

    // D-pad navigation scrolls the *focused card* into view, and a card's bounds stop at the card —
    // so arriving at a row from below parked its title just above the fold, which is why a flick
    // with a finger showed the heading and the same move on the pad did not. Asking for the whole
    // row instead brings the title along with the cards.
    val bringRowIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringRowIntoView)
                .onFocusChanged { if (it.hasFocus) scope.launch { bringRowIntoView.bringIntoView() } },
    ) {
        // Near-black in both themes, because both backgrounds are now light amber. This was
        // onPrimaryContainer, which is a *pale* amber in the dark theme — fine over the deep brown
        // the background used to be there, washed out over the light amber it is now.
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = IconScreen.onScreenColour(),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp),
        )
        // Margin as layout padding rather than contentPadding. Focus-driven scrolling brings a
        // card's bounds to the edge of the *viewport*, which ate the content padding and left the
        // first card flush against the screen after D-pad navigation. Padding the row instead
        // makes the margin part of the viewport, so nothing can scroll into it.
        LazyRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            items(games.size, key = { games[it].id }) { index ->
                val game = games[index]
                LemuroidGameCard(
                    modifier =
                        Modifier
                            .widthIn(0.dp, 144.dp)
                            .animateItem(),
                    game = game,
                    saveMarks = saveMarks[game.id],
                    onClick = { onGameClicked(game) },
                    onLongClick = { onGameLongClick(game) },
                )
            }
        }
    }
}

@Composable
private fun HomeNotification(
    titleId: Int,
    messageId: Int,
    actionId: Int,
    enabled: Boolean = true,
    onAction: () -> Unit = { },
) {
    ElevatedCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(titleId),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(messageId),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                modifier = Modifier.align(Alignment.End),
                onClick = onAction,
                enabled = enabled,
            ) {
                Text(stringResource(id = actionId))
            }
        }
    }
}
