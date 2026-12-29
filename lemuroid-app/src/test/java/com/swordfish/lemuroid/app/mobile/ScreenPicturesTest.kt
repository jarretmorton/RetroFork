package com.swordfish.lemuroid.app.mobile

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.home.HomeScreen
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.main.Banner
import com.swordfish.lemuroid.app.mobile.feature.main.ContextActionContent
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.PinBehindPadQuestion
import com.swordfish.lemuroid.app.mobile.feature.main.TokenExpiryStrip
import com.swordfish.lemuroid.app.mobile.feature.main.goBackInsideTheApp
import com.swordfish.lemuroid.app.mobile.feature.savehistory.DeleteQuestion
import com.swordfish.lemuroid.app.mobile.feature.savehistory.DeleteSlotQuestion
import com.swordfish.lemuroid.app.mobile.feature.savehistory.PlayQuestion
import com.swordfish.lemuroid.app.mobile.feature.savehistory.PlayRequest
import com.swordfish.lemuroid.app.mobile.feature.savehistory.RestoreQuestion
import com.swordfish.lemuroid.app.mobile.feature.savehistory.SaveHistoryContent
import com.swordfish.lemuroid.app.mobile.feature.savehistory.SaveHistoryViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.general.AboutSettings
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsContent
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.AccountSyncContent
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.GitHubSyncActions
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.GitHubSyncContent
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.GitHubSyncViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SyncChoiceCard
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.TokenHelp
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppMessageHost
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ConfirmResetDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.findActivity
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.SaveMarks
import com.swordfish.lemuroid.lib.savesync.github.GitHubProblem
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncEngine
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncSettings
import com.swordfish.lemuroid.lib.savesync.github.SaveSyncChoice
import com.swordfish.lemuroid.lib.savesync.github.SavedCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/** Draws the main screens to `build/pictures`, to be looked at. Fails only if one cannot be drawn. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class ScreenPicturesTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun settings() = picture("settings") { Settings() }

    @Test
    @Config(qualifiers = "+night")
    fun settingsDark() = picture("settings-dark") { Settings() }

    /** Every section at once, on a screen as tall as the page. */
    @Test
    @Config(qualifiers = "+h2100dp")
    fun settingsWhole() = picture("settings-whole") { Settings() }

    /** The phone this app is made for: the tagline shrinks and stays. */
    @Test
    @Config(qualifiers = "+w384dp")
    fun phone384() {
        picture("phone-384") { Settings() }
        rule.onNodeWithText("Retro games with over screen control").assertIsDisplayed()
    }

    /** Too narrow for the tagline, so the name moves to the middle of the icon. */
    @Test
    @Config(qualifiers = "+w360dp")
    fun narrow() = picture("narrow") { Settings() }

    @Test
    @Config(qualifiers = "+h1300dp")
    fun largeText() = picture("large-text", fontScale = 1.5f) { Settings() }

    @Test
    fun about() =
        picture("about") {
            LemuroidSettingsPage(title = "Advanced settings", onBack = {}) { AboutSettings(initiallyOpen = true) }
        }

    /** The badges on the covers, for each mix of saves. */
    @Test
    @Config(qualifiers = "+w384dp")
    fun library() = picture("library") { Library() }

    @Test
    @Config(qualifiers = "+w384dp-night")
    fun libraryDark() = picture("library-dark") { Library() }

    /** The bar open and nothing typed yet, then two results, then none. */
    @Test
    @Config(qualifiers = "+w384dp")
    fun searchOpen() = picture("search-open") { Library(query = "") }

    @Test
    @Config(qualifiers = "+w384dp-night")
    fun searchResults() = picture("search-results") { Library(query = "r") }

    @Test
    @Config(qualifiers = "+w384dp")
    fun searchNone() = picture("search-none") { Library(query = "zz") }

    /** The bar opens, narrows the library as it is typed in, and closes again. */
    @Test
    @Config(qualifiers = "+w384dp")
    fun searchWorks() {
        val query = mutableStateOf<String?>(null)
        rule.setContent { AppTheme { Library(query.value) { query.value = it } } }

        rule.onNodeWithContentDescription("Search games").performClick()
        rule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("tur")
        rule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("bo")
        assertEquals("turbo", query.value)
        rule.onNodeWithText("Results").assertIsDisplayed()
        rule.onAllNodesWithText("Turbo Karts").assertCountEquals(1)
        rule.onAllNodesWithText("Star Racer").assertCountEquals(0)

        rule.onNodeWithContentDescription("Close search").performClick()
        assertNull(query.value)
        rule.onNodeWithText("Favorites").assertIsDisplayed()
    }

    /** The app's own keyboard, above where a clip-on controller would be. */
    @Test
    @Config(qualifiers = "+w384dp-h532dp-night")
    fun padKeyboard() = picture("pad-keyboard") { Library(query = "", hasClipOnPad = true) }

    @Test
    @Config(qualifiers = "+w384dp-h532dp")
    fun padKeyboardLight() {
        val query = mutableStateOf<String?>("")
        picture("pad-keyboard-light") { Library(query.value, hasClipOnPad = true) { query.value = it } }
        rule.onNodeWithText("t").performClick()
        rule.onNodeWithText("u").performClick()
        rule.onNodeWithText("123").performClick()
        rule.waitForIdle()
        captureScreenRoboImage("build/pictures/pad-keyboard-typed.png")
        rule.onNodeWithText("6").performClick()
        rule.onNodeWithContentDescription("Delete a letter").performClick()
        assertEquals("tu", query.value)

        rule.onNodeWithText("Done").performClick()
        rule.onAllNodesWithText("Space").assertCountEquals(0)
        rule.onNodeWithText("tu").performClick()
        rule.onNodeWithText("Space").assertIsDisplayed()
    }

    /** The game the controller is on is bigger than the rest, and whole, also at the ends of a shelf. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "+w384dp-h532dp-night")
    fun highlightedGame() {
        val query = mutableStateOf<String?>(null)
        val titles = mutableStateOf(GAMES)
        lateinit var input: InputModeManager
        rule.setContent {
            input = LocalInputModeManager.current
            AppTheme { Library(query.value, titles = titles.value) }
        }

        fun assertGrown(title: String) {
            rule.waitForIdle()
            val card = rule.onAllNodesWithText(title)[0]
            card.assertIsFocused()
            // The cover's bounds are without what the screen or an end of the shelf cuts off, so it
            // is that wide only if whole.
            val cover = rule.onAllNodesWithContentDescription(title, useUnmergedTree = true)[0]
            val node = card.fetchSemanticsNode()
            assertEquals(title, node.size.width * 1.12f, cover.fetchSemanticsNode().boundsInRoot.width, 2f)
            // A shelf lets things stick out above and below, but the banner doesn't.
            val growth = node.size.height * 0.06f
            val banner = rule.onNodeWithText("RetroFork").fetchSemanticsNode().boundsInRoot
            assertTrue(title, node.positionInRoot.y - growth > banner.bottom)
            val bottom = rule.onRoot().fetchSemanticsNode().size.height
            assertTrue(title, node.positionInRoot.y + node.size.height + growth < bottom)
        }

        fun press(code: Int) = rule.onRoot().performKeyInput { pressKey(Key(code)) }

        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        rule.onAllNodesWithText("Star Racer")[0].requestFocus()
        assertGrown("Star Racer")
        captureScreenRoboImage("build/pictures/highlight-first.png")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertGrown("Turbo Karts")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertGrown("Mini Golf")
        captureScreenRoboImage("build/pictures/highlight-last.png")
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertGrown("Star Racer")

        query.value = "r"
        rule.waitForIdle()
        rule.onNodeWithText("Turbo Karts").requestFocus()
        assertGrown("Turbo Karts")
        captureScreenRoboImage("build/pictures/highlight-results.png")

        // Lines of results, down past the end of the screen and back up under the banner.
        titles.value = List(8) { "Game $it" }
        query.value = "game"
        rule.waitForIdle()
        rule.onNodeWithText("Game 7").requestFocus()
        assertGrown("Game 7")
        listOf("Game 5", "Game 3", "Game 1").forEach {
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertGrown(it)
        }
        captureScreenRoboImage("build/pictures/highlight-lines.png")
        listOf("Game 3", "Game 5", "Game 7").forEach {
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertGrown(it)
        }
    }

    /** Left and Right stay in the row they are in, however often they are pressed. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "+w384dp-h532dp-night")
    fun rowsHaveEnds() {
        val query = mutableStateOf<String?>(null)
        lateinit var input: InputModeManager
        rule.setContent {
            input = LocalInputModeManager.current
            AppTheme { Library(query.value, titles = List(8) { "Game $it" }) }
        }

        fun press(
            code: Int,
            times: Int = 1,
        ) = repeat(times) {
            rule.onRoot().performKeyInput { pressKey(Key(code)) }
            rule.waitForIdle()
        }

        fun assertOn(
            title: String,
            shelf: Int = 0,
        ) = rule.onAllNodesWithText(title)[shelf].assertIsFocused()

        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        rule.onAllNodesWithText("Game 0")[0].requestFocus()
        // Past the games that are on screen, then more often than there are games.
        press(KeyEvent.KEYCODE_DPAD_RIGHT, times = 4)
        assertOn("Game 4")
        press(KeyEvent.KEYCODE_DPAD_RIGHT, times = 6)
        assertOn("Game 7")
        press(KeyEvent.KEYCODE_DPAD_LEFT, times = 10)
        assertOn("Game 0")

        // Up still leaves the row, and Down goes back to it.
        press(KeyEvent.KEYCODE_DPAD_UP)
        rule.onNodeWithContentDescription("Search games").assertIsFocused()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        rule.onNodeWithContentDescription("Search games").assertIsNotFocused()

        query.value = "game"
        rule.waitForIdle()
        rule.onNodeWithText("Game 7").requestFocus()
        press(KeyEvent.KEYCODE_DPAD_RIGHT, times = 3)
        assertOn("Game 6")
        press(KeyEvent.KEYCODE_DPAD_LEFT, times = 3)
        assertOn("Game 7")
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertOn("Game 5")
    }

    /** With nothing but the controller: open, type, delete, Done, start a game, and B to close. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "+w384dp-h532dp-night")
    fun padKeyboardByController() {
        val query = mutableStateOf<String?>(null)
        val started = mutableListOf<String>()
        lateinit var input: InputModeManager
        lateinit var back: OnBackPressedDispatcher
        rule.setContent {
            input = LocalInputModeManager.current
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            AppTheme {
                Library(query.value, hasClipOnPad = true, onGame = { started += it.title }) { query.value = it }
            }
        }

        fun press(vararg codes: Int) =
            codes.forEach {
                rule.onRoot().performKeyInput { pressKey(Key(it)) }
                rule.waitForIdle()
            }

        // MainActivity makes this of B, before any key gets here.
        fun pressB() {
            rule.runOnIdle { back.goBackInsideTheApp() }
            rule.waitForIdle()
        }
        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        rule.onNodeWithContentDescription("Search games").requestFocus()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("", query.value)

        // From g, up is t; then right is y, and X takes that away again.
        press(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A)
        press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_A)
        assertEquals("ty", query.value)
        press(KeyEvent.KEYCODE_BUTTON_X)
        assertEquals("t", query.value)
        captureScreenRoboImage("build/pictures/pad-keyboard-highlight.png")

        repeat(3) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        repeat(3) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        press(KeyEvent.KEYCODE_BUTTON_A)
        rule.onAllNodesWithText("Space").assertCountEquals(0)
        assertEquals("t", query.value)
        assertEquals(emptyList<String>(), started)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, started.size)

        pressB()
        assertNull(query.value)
        rule.onNodeWithContentDescription("Search games").assertIsFocused()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        rule.onNodeWithText("Space").assertIsDisplayed()
        pressB()
        assertNull(query.value)
    }

    /** B leads out of Settings, however often it was pressed in the library before. */
    @Test
    fun backNeverEmptiesTheNavigation() {
        lateinit var navController: NavHostController
        lateinit var back: OnBackPressedDispatcher
        rule.setContent {
            navController = rememberNavController()
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            NavHost(navController, "library") {
                composable("library") { Text("Library") }
                composable("settings") { Text("Settings") }
            }
        }
        repeat(2) {
            rule.runOnIdle { back.goBackInsideTheApp() }
            rule.runOnIdle { back.goBackInsideTheApp() }
            rule.runOnIdle { navController.navigate("settings") { launchSingleTop = true } }
            rule.onNodeWithText("Settings").assertIsDisplayed()
            rule.runOnIdle { back.goBackInsideTheApp() }
            rule.onNodeWithText("Library").assertIsDisplayed()
            assertEquals("library", navController.currentDestination?.route)
        }
    }

    @Test
    fun resetQuestion() =
        picture("reset-question") {
            ConfirmResetDialog(
                title = stringResource(R.string.factory_reset_question),
                paragraphs =
                    listOf(
                        stringResource(R.string.factory_reset_clears_all),
                        stringResource(R.string.factory_reset_keeps),
                    ),
                onConfirm = {},
                onDismiss = {},
            )
        }

    /** A screen with a message host shows the message itself, and no toast is made. */
    @Test
    fun message() {
        picture("message") {
            val activity = LocalContext.current.findActivity()
            AppMessageHost()
            LaunchedEffect(Unit) { activity?.displayToast("Please close the current game first") }
        }

        rule.onNodeWithText("Please close the current game first").assertExists()
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    @Config(qualifiers = "+w384dp-h1500dp")
    fun saveSync() = picture("save-sync") { SaveSync(SYNCED, FILLED_IN) }

    @Test
    @Config(qualifiers = "+w384dp-h1500dp-night")
    fun saveSyncDark() = picture("save-sync-dark") { SaveSync(SYNCED, FILLED_IN) }

    /** The first visit: nothing filled in yet. */
    @Test
    @Config(qualifiers = "+w384dp-h1300dp")
    fun saveSyncNew() =
        picture("save-sync-new") {
            SaveSync(GitHubSyncSettings.State(), GitHubSyncViewModel.Form(device = "Phone"))
        }

    @Test
    @Config(qualifiers = "+w384dp-h1500dp")
    fun saveSyncFailed() =
        picture("save-sync-failed") {
            val failed = GitHubSyncSettings.LastSync(completedAt = SAVED_AT, problem = GitHubProblem.BAD_TOKEN)
            SaveSync(
                SYNCED.copy(lastSync = failed),
                FILLED_IN,
                GitHubSyncViewModel.Message("GitHub refused the token.", isError = true),
            )
        }

    @Test
    @Config(qualifiers = "+w384dp")
    fun saveSyncOneDrive() =
        picture("save-sync-onedrive") {
            Column {
                Banner(MainRoute.SETTINGS_SAVE_SYNC) {}
                LemuroidSettingsPage(title = stringResource(R.string.save_sync_title), onBack = {}) {
                    SyncChoiceCard(SaveSyncChoice.ACCOUNT, "OneDrive") {}
                    AccountSyncContent(
                        SaveSyncSettingsViewModel.State(isConfigured = true, provider = "OneDrive"),
                        isSyncInProgress = false,
                    )
                }
            }
        }

    @Test
    @Config(qualifiers = "+w384dp")
    fun tokenHelp() =
        picture("token-help") {
            LemuroidSettingsPage(title = "Help", onBack = {}) { LemuroidCardSettingsGroup { TokenHelp() } }
        }

    @Test
    @Config(qualifiers = "+w384dp")
    fun saveHistory() =
        picture("save-history") {
            Column {
                Banner(MainRoute.SAVE_HISTORY) {}
                SaveHistory(HISTORY.copy(slots = SLOTS))
            }
        }

    /** Above a clip-on pad, where the D-pad does the scrolling: the last save shows whole. */
    @Test
    @Config(qualifiers = "+w384dp-h532dp-night")
    fun saveHistoryLast() {
        lateinit var input: InputModeManager
        rule.setContent {
            input = LocalInputModeManager.current
            AppTheme {
                Column {
                    Banner(MainRoute.SAVE_HISTORY) {}
                    SaveHistory(HISTORY.copy(slots = SLOTS + SLOTS, copies = HISTORY.copies.take(1)))
                }
            }
        }
        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        rule.onNodeWithContentDescription("Play").requestFocus()
        rule.waitForIdle()
        captureScreenRoboImage("build/pictures/save-history-last.png")

        val button = rule.onNodeWithContentDescription("Play").getUnclippedBoundsInRoot()
        val screen = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue("$button in $screen", screen.bottom - button.bottom > 24.dp)
    }

    @Test
    @Config(qualifiers = "+w384dp-night")
    fun saveHistoryDark() =
        picture("save-history-dark") {
            Column {
                Banner(MainRoute.SAVE_HISTORY) {}
                TokenExpiryStrip(System.currentTimeMillis()) {}
                SaveHistory(HISTORY.copy(isCurrent = false, hasMore = true))
            }
        }

    @Test
    @Config(qualifiers = "+w384dp")
    fun saveHistoryFailed() =
        picture("save-history-failed") {
            SaveHistory(HISTORY.copy(copies = emptyList(), problem = GitHubProblem.OFFLINE))
        }

    @Test
    @Config(qualifiers = "+w384dp")
    fun restoreQuestion() = picture("restore-question") { RestoreQuestion(GAME, HISTORY.copies[1], {}, {}) }

    @Test
    @Config(qualifiers = "+w384dp")
    fun pinBehindPad() = picture("pin-behind-pad") { PinBehindPadQuestion({}, {}) }

    @Test
    @Config(qualifiers = "+w384dp")
    fun playQuestion() =
        picture("play-question") { PlayQuestion(GAME, PlayRequest(1, SAVED_AT - DAY) {}, SAVED_AT, {}) }

    @Test
    @Config(qualifiers = "+w384dp")
    fun deleteSlotQuestion() = picture("delete-slot-question") { DeleteSlotQuestion(GAME, SLOTS[1], {}, {}) }

    @Test
    @Config(qualifiers = "+w384dp-night")
    fun deleteQuestion() = picture("delete-question-dark") { DeleteQuestion(GAME, HISTORY.copies[1], {}, {}) }

    @Test
    @Config(qualifiers = "+w384dp")
    fun gameSheet() =
        picture("game-sheet") {
            Surface {
                ContextActionContent(
                    selectedGame = GAME,
                    onGamePlay = {},
                    selectedGameState = remember { mutableStateOf(GAME) },
                    onGameRestart = {},
                    onSaveHistory = {},
                    onFavoriteToggle = { _, _ -> },
                    shortcutSupported = true,
                    hasSaveHistory = true,
                    onCreateShortcut = {},
                )
            }
        }

    @Composable
    private fun Library(
        query: String? = null,
        hasClipOnPad: Boolean = false,
        titles: List<String> = GAMES,
        onGame: (Game) -> Unit = {},
        onSearch: (String?) -> Unit = {},
    ) {
        val games =
            titles.mapIndexed {
                    i,
                    it,
                ->
                GAME.copy(id = i, title = it)
            }
        val row = HomeViewModel.SystemRow("n64", "Nintendo 64", 64, 1996, games.reversed())
        Column {
            Banner(MainRoute.HOME) {}
            HomeScreen(
                state = HomeViewModel.UIState(favoritesGames = games, systemRows = listOf(row)),
                saveMarks = mapOf(0 to SaveMarks(true, 2), 1 to SaveMarks(true, 0), 2 to SaveMarks(false, 1)),
                searchQuery = query,
                onSearch = onSearch,
                onGameClicked = onGame,
                onGameLongClick = {},
                onEnableNotificationsClicked = {},
                onEnableMicrophoneClicked = {},
                onSetDirectoryClicked = {},
                onGrantStorageAccessClicked = {},
                hasClipOnPad = hasClipOnPad,
            )
        }
    }

    @Composable
    private fun SaveSync(
        settings: GitHubSyncSettings.State,
        form: GitHubSyncViewModel.Form,
        message: GitHubSyncViewModel.Message? = null,
    ) {
        Column {
            Banner(MainRoute.SETTINGS_SAVE_SYNC) {}
            LemuroidSettingsPage(title = stringResource(R.string.save_sync_title), onBack = {}) {
                SyncChoiceCard(SaveSyncChoice.GITHUB, "OneDrive") {}
                GitHubSyncContent(
                    state = GitHubSyncViewModel.State(SaveSyncChoice.GITHUB, settings),
                    form = form,
                    message = message,
                    isTesting = false,
                    actions = GitHubSyncActions(),
                )
            }
        }
    }

    @Composable
    private fun SaveHistory(state: SaveHistoryViewModel.State) =
        SaveHistoryContent(
            state = state,
            onBack = {},
            onPlaySave = {},
            onPlaySlot = {},
            onRestore = { _, _ -> },
            onDelete = {},
            onDeleteSlot = {},
            onLoadMore = {},
            onRetry = {},
        )

    @Composable
    private fun Settings() {
        Column {
            Banner(MainRoute.SETTINGS) {}
            SettingsContent(
                state = SettingsViewModel.State(),
                scanInProgress = false,
                indexingInProgress = false,
                onChangeFolder = {},
                navController = rememberNavController(),
            )
        }
    }

    private fun picture(
        name: String,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent { AppTheme(content) }
        rule.waitForIdle()
        captureScreenRoboImage("build/pictures/$name.png")
    }
}

private const val PHONE = "w412dp-h915dp-xhdpi"

private val GAMES = listOf("Star Racer", "Turbo Karts", "Mini Golf")

private const val DAY = 24 * 60 * 60 * 1000L
private const val SAVED_AT = 1_798_391_520_000L

private val SYNCED =
    GitHubSyncSettings.State(
        choice = SaveSyncChoice.GITHUB,
        details = GitHubSyncSettings.Details(repository = "Owner/retrofork-saves", branch = "main"),
        hasToken = true,
        lastSync =
            GitHubSyncSettings.LastSync(
                completedAt = SAVED_AT,
                conflicts = listOf(GitHubSyncEngine.Conflict("saves/n64/Star Racer.srm", "Tablet")),
            ),
    )

private val FILLED_IN =
    GitHubSyncViewModel.Form(
        repository = "Owner/retrofork-saves",
        branch = "main",
        token = "github_pat_example",
        tokenExpires = System.currentTimeMillis() + 90 * DAY,
        device = "Phone",
    )

private val GAME =
    Game(
        id = 1,
        fileName = "Star Racer.z64",
        fileUri = "",
        title = "Star Racer",
        systemId = SystemID.N64.dbname,
        developer = null,
        coverFrontUrl = null,
        lastIndexedAt = 0,
    )

/** One of them without a picture, as after a core changed. */
private val SLOTS =
    listOf(
        SaveHistoryViewModel.Slot(
            slot = 1,
            savedAt = SAVED_AT,
            picture =
                Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
                    .apply { eraseColor(Color.BLUE) }
                    .asImageBitmap(),
        ),
        SaveHistoryViewModel.Slot(slot = 4, savedAt = SAVED_AT - DAY, picture = null),
    )

private val HISTORY =
    SaveHistoryViewModel.State(
        game = GAME,
        copies =
            listOf(
                SavedCopy("a", SAVED_AT, "Tablet", restored = false),
                SavedCopy("b", SAVED_AT - DAY, "Phone", restored = true),
                SavedCopy("c", SAVED_AT - 3 * DAY, "Phone", restored = false),
                SavedCopy("d", SAVED_AT - 9 * DAY, null, restored = false),
            ),
        isCurrent = true,
        isLoading = false,
    )
