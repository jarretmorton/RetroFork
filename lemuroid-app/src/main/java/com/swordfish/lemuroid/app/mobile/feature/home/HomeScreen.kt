package com.swordfish.lemuroid.app.mobile.feature.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ForkMark
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.IconScreen
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberClipOnPadAttached
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberEdgeSnapFlingBehavior
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.settings.FocusMargin
import com.swordfish.lemuroid.common.displayDetailsSettingsScreen
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.SaveMarks
import kotlinx.coroutines.launch
import android.view.KeyEvent as AndroidKeyEvent

private val CARD_WIDTH = 144.dp
private val SHELF_MARGIN = 16.dp

/**
 * The part of the space above a heading that belongs to its own item. The first heading does
 * without, because its search button needs the room.
 */
private val HEADING_GAP = 12.dp

private const val FIRST_ITEM = "first"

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
        viewModel.searchQuery,
        viewModel::search,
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
    searchQuery: String?,
    onSearch: (String?) -> Unit,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onEnableNotificationsClicked: () -> Unit,
    onEnableMicrophoneClicked: () -> Unit,
    onSetDirectoryClicked: () -> Unit,
    onGrantStorageAccessClicked: () -> Unit,
    hasClipOnPad: Boolean = rememberClipOnPadAttached().value,
) {
    // A LazyColumn rather than a scrolling Column so the sections are addressable items, which is
    // what makes snapping possible: with a clip-on pad the screen is short enough that a row would
    // otherwise sit half-visible below the one above it.
    //
    // Snapping to the edge you are travelling towards rather than always to the same one. See
    // rememberEdgeSnapFlingBehavior; the short version is that Foundation's own snapping left the
    // row you were chasing half off the bottom of the screen on the way down.
    val listState = rememberLazyListState()

    val shelves = shelves(state)
    val results =
        remember(state.systemRows, searchQuery) {
            searchQuery
                ?.takeIf { it.isNotBlank() }
                ?.let { query -> searchGames(state.systemRows.flatMap { it.games }, query) }
        }
    // On a line of its own: called only when there are results, it rebuilt the list as typing began.
    val cardsPerLine = cardsPerLine()
    val resultLines = results?.chunked(cardsPerLine).orEmpty()

    // Opens with the search, but not when coming back from a game to its results.
    val padKeyboard = remember(searchQuery == null) { mutableStateOf(searchQuery?.isEmpty() == true) }
    val showsPadKeyboard = hasClipOnPad && searchQuery != null && padKeyboard.value

    // The keyboard covers the lower results, so it goes as soon as someone scrolls to them.
    val focusManager = LocalFocusManager.current
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged) {
        if (isDragged && searchQuery != null) {
            focusManager.clearFocus()
            padKeyboard.value = false
        }
    }

    val openGame = { game: Game ->
        padKeyboard.value = false
        onGameClicked(game)
    }

    val inputMode = LocalInputModeManager.current
    val searchButtonFocus = remember { FocusRequester() }

    // Also the pad's B, which MainActivity turns into Back before any key reaches this screen.
    BackHandler(enabled = searchQuery != null) {
        // The button is not there if it has scrolled away.
        if (inputMode.inputMode == InputMode.Keyboard) runCatching { searchButtonFocus.requestFocus() }
        onSearch(null)
    }

    // X deletes, also while the focus is on a game above the keyboard.
    fun onPadButton(event: KeyEvent): Boolean {
        val isDelete = showsPadKeyboard && event.key.nativeKeyCode == AndroidKeyEvent.KEYCODE_BUTTON_X
        if (isDelete && event.type == KeyEventType.KeyDown) onSearch(searchQuery.orEmpty().dropLast(1))
        return isDelete
    }

    // Amber, because the icon is a handheld and this is its screen: the bars keep the colour of
    // the device's body and the content takes the colour of the display set into it. See
    // IconScreen for how light that amber ended up and why.
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(IconScreen.brush())
                .onPreviewKeyEvent(::onPadButton),
    ) {
        // Fixed, so the rows slide over it. That is the whole point of a single large mark rather
        // than a texture: standing still while the library scrolls is what lets it be read.
        ForkMark(modifier = Modifier.align(Alignment.Center))

        Column {
            LazyColumn(
                state = listState,
                flingBehavior = rememberEdgeSnapFlingBehavior(listState),
                modifier = Modifier.weight(1f).padding(top = 16.dp - HEADING_GAP, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp - HEADING_GAP),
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
                            modifier = Modifier.fillMaxWidth().padding(top = HEADING_GAP),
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
                // One item whether it holds a shelf or results, so that typing does not replace the
                // search bar that is being typed in.
                shelves.firstOrNull()?.let { first ->
                    item(key = FIRST_ITEM) {
                        LibraryItem {
                            SearchHeading(
                                title = first.title,
                                query = searchQuery,
                                onQueryChange = onSearch,
                                padKeyboard = padKeyboard.takeIf { hasClipOnPad },
                                buttonFocus = searchButtonFocus,
                            )
                            when {
                                results == null ->
                                    ShelfCards(first.games, saveMarks, openGame, onGameLongClick, top = 4.dp)
                                results.isEmpty() ->
                                    Heading(
                                        stringResource(R.string.library_search_none),
                                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    )
                                else ->
                                    // Further down than a shelf, or the highlighted game would grow over the search bar.
                                    ResultCards(resultLines.first(), saveMarks, openGame, onGameLongClick, top = 12.dp)
                            }
                        }
                    }
                }
                if (results == null) {
                    items(shelves.drop(1), key = { it.id }) { shelf ->
                        LibraryItem {
                            Heading(shelf.title, Modifier.padding(start = 16.dp, top = HEADING_GAP, end = 16.dp))
                            ShelfCards(shelf.games, saveMarks, openGame, onGameLongClick)
                        }
                    }
                } else {
                    items(resultLines.drop(1), key = { "result ${it.first().id}" }) { line ->
                        LibraryItem {
                            ResultCards(line, saveMarks, openGame, onGameLongClick, top = 0.dp)
                        }
                    }
                }
            }

            if (showsPadKeyboard) {
                PadKeyboard(
                    onCharacter = { onSearch(searchQuery.orEmpty() + it) },
                    onDelete = { onSearch(searchQuery.orEmpty().dropLast(1)) },
                    onDone = {
                        if (inputMode.inputMode == InputMode.Keyboard) focusManager.moveFocus(FocusDirection.Up)
                        padKeyboard.value = false
                    },
                )
            }
        }
    }
}

private data class Shelf(val id: String, val title: String, val games: List<Game>)

/**
 * The shelves that hold anything: an empty one is a zero-height item, and the column would still
 * put its spacing under it.
 *
 * After Favorites and Recents comes the whole library, one shelf per system, oldest console first.
 * This is what the Systems tab and its grid became: the games are here rather than two taps away,
 * and the two shelves above are the shortcuts to the ones you actually want.
 */
@Composable
private fun shelves(state: HomeViewModel.UIState): List<Shelf> {
    val favorites = Shelf("favorites", stringResource(R.string.favorites), state.favoritesGames)
    val recents = Shelf("recents", stringResource(R.string.recent), state.recentGames)
    return remember(state, favorites.title, recents.title) {
        (listOf(favorites, recents) + state.systemRows.map { Shelf(it.id, it.title, it.games) })
            .filter { it.games.isNotEmpty() }
    }
}

/** How many covers fit side by side, with the shelves' margins and spacing. */
@Composable
private fun cardsPerLine(): Int {
    val forCards = LocalConfiguration.current.screenWidthDp.dp - 32.dp
    return ((forCards + 16.dp) / (CARD_WIDTH + 16.dp)).toInt().coerceAtLeast(1)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryItem(content: @Composable ColumnScope.() -> Unit) {
    // D-pad navigation scrolls the *focused card* into view, and a card's bounds stop at the card —
    // so arriving at a row from below parked its title just above the fold, which is why a flick
    // with a finger showed the heading and the same move on the pad did not. Asking for the whole
    // row instead brings the title along with the cards.
    //
    // And a little above it, where the highlighted card of a line of results grows into.
    val bringRowIntoView = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val above = with(LocalDensity.current) { HEADING_GAP.toPx() }
    val scope = rememberCoroutineScope()

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringRowIntoView)
                .onSizeChanged { size = it }
                .onFocusChanged {
                    val row = Rect(0f, -above, size.width.toFloat(), size.height.toFloat())
                    if (it.hasFocus) scope.launch { bringRowIntoView.bringIntoView(row) }
                },
        content = content,
    )
}

/**
 * Left and Right stop at the ends of a row of games. Without this, Compose goes on to the nearest
 * thing further that way on the whole screen: from the last game, a button in the banner.
 */
private fun Modifier.staysInRow(): Modifier =
    focusProperties {
        onExit = {
            if (requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right) {
                cancelFocusChange()
            }
        }
    }.focusGroup()

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfCards(
    games: List<Game>,
    saveMarks: Map<Int, SaveMarks>,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    top: Dp = 16.dp,
) {
    // The margin is inside the row, because a row cuts off what sticks out at its ends, and the
    // highlighted card grows into the margin. Scrolling to a card would go to the card's own edge
    // and so use up that margin; FocusMargin keeps it.
    val margin = with(LocalDensity.current) { SHELF_MARGIN.toPx() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { FocusMargin(margin) }) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().staysInRow(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(start = SHELF_MARGIN, top = top, end = SHELF_MARGIN, bottom = 16.dp),
        ) {
            items(games.size, key = { games[it].id }) { index ->
                val game = games[index]
                LemuroidGameCard(
                    modifier =
                        Modifier
                            .widthIn(0.dp, CARD_WIDTH)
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
private fun ResultCards(
    games: List<Game>,
    saveMarks: Map<Int, SaveMarks>,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    top: Dp,
) {
    Row(
        modifier = Modifier.staysInRow().padding(start = 16.dp, top = top, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        games.forEach { game ->
            key(game.id) {
                LemuroidGameCard(
                    modifier = Modifier.width(CARD_WIDTH),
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
                .padding(start = 16.dp, top = HEADING_GAP, end = 16.dp),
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
