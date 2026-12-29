package com.swordfish.lemuroid.app.mobile.feature.main

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.AccelerateDecelerateInterpolator
import android.window.SplashScreenView
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.app.mobile.feature.home.HomeScreen
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.savehistory.SaveHistoryScreen
import com.swordfish.lemuroid.app.mobile.feature.savehistory.SaveHistoryViewModel
import com.swordfish.lemuroid.app.mobile.feature.search.SearchScreen
import com.swordfish.lemuroid.app.mobile.feature.search.SearchViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.diagnostics.DiagnosticsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.rumbleandtilt.RumbleAndTiltScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.GitHubSyncViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppMessageHost
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.IconScreen
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberClipOnPadInset
import com.swordfish.lemuroid.app.shared.GameInteractor
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.ext.feature.review.ReviewManager
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.injection.PerActivity
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.savesync.github.GitHubSaveSync
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.EmulationTreeMigration
import dagger.Provides
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import javax.inject.Inject
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * How the splash hands over to the library: by falling into the icon's screen.
 *
 * The icon grows until the fork moulded into its screen is the size the fork behind the library
 * is, and only then dissolves. Because the icon's screen is the same amber the library is painted
 * with, the dissolve happens between two things that already look alike — the screen you were
 * looking at simply becomes the screen you are now in.
 *
 * Two earlier attempts read as a cut rather than a transition. The first faded on an accelerating
 * curve, which holds the splash opaque and then drops it all at once. The second — trying to start
 * the transition sooner — gave the fade a *shorter* duration than the growth, which made it worse
 * for a reason that should have been obvious: the splash was gone by 38% and the rest of the
 * growth happened behind an already-invisible view. The fade has to be the **last** part of the
 * motion, not the first.
 */
private const val SPLASH_EXIT_MILLIS = 750L
private const val SPLASH_FADE_START_MILLIS = 430L

/**
 * Where the fork sits inside the icon, on the 108-unit grid `tools/gen_icons.py` draws it on:
 * centred horizontally, and centred vertically on y=43 of 108.
 *
 * The zoom pivots here so the fork grows *in place* rather than sliding, and the icon is shifted
 * first so that place is where the library's own fork will be. Pivoting on the icon's centre
 * instead sent the screen climbing off the top of the display; pivoting here but not shifting left
 * the fork about a hundred pixels high, because the splash centres the icon on the display while
 * the library centres its fork under the banner.
 */
private const val ICON_FORK_CENTRE_Y = 43f / 108f

/** What the fork spans across the icon, same grid: 15.9 units of 108. */
private const val ICON_FORK_WIDTH_FRACTION = 15.9f / 108f

/** Used only if the icon reports no width; and sanity bounds on what the sum can ask for. */
private const val SPLASH_FALLBACK_GROWTH = 3.5f
private const val SPLASH_MIN_GROWTH = 1.5f
private const val SPLASH_MAX_GROWTH = 6f

private const val SPLASH_CONTENT_MILLIS = 750
private const val SPLASH_CONTENT_START = 0.98f

/** Never leave the library sitting at its entrance scale if the exit listener does not arrive. */
private const val SPLASH_HANDOFF_TIMEOUT_MILLIS = 1500L

@OptIn(DelicateCoroutinesApi::class)
class MainActivity : RetrogradeComponentActivity(), BusyActivity {
    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var gitHubSaveSync: GitHubSaveSync

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    @Inject
    lateinit var gameInteractor: GameInteractor

    @Inject
    lateinit var biosManager: BiosManager

    @Inject
    lateinit var settingsInteractor: SettingsInteractor

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    private val reviewManager = ReviewManager()

    /**
     * Set from composition so [dispatchKeyEvent] can reach the back stack.
     *
     * Key events arrive at the activity, not at a composable, and a pad button that navigates has
     * to know where it already is.
     */
    private var navController: NavHostController? = null

    /**
     * Whether the system splash has started getting out of the way.
     *
     * Starts true where there is no splash to wait for, so those launches simply fade in.
     */
    private val splashHandedOver =
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { view -> openOutOfSplash(view) }
        }

        GlobalScope.safeLaunch {
            reviewManager.initialize(applicationContext)
        }

        // One-shot move of saves and states into the visible Emulation tree. Self-marking, and
        // a no-op until All Files access has been granted, so it is safe to call every launch.
        GlobalScope.safeLaunch {
            EmulationTreeMigration(directoriesManager, retrogradeDb).runIfNeeded()
        }

        setContent {
            val controller = rememberNavController()
            this.navController = controller
            MainScreen(controller)
        }
    }

    /**
     * The icon opens into the library.
     *
     * Taking the exit animation over means the system holds the splash until [SplashScreenView.remove]
     * is called, so this owns the handoff: the icon falls towards its own screen, and only once
     * that screen is about the size of the library's does it dissolve into it.
     *
     * Android 12 and later only. Below that there is no system splash to animate out of, and a
     * cold start goes straight to the library as it always did.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun openOutOfSplash(view: SplashScreenView) {
        // Releases the library's own entrance, so the two overlap. Keyed on the exit rather than on
        // first composition, which was the other half of the jump: composition happens while the
        // splash is still up, so the library had finished appearing behind it and the splash was
        // simply vanishing off a settled screen.
        splashHandedOver.value = true

        val icon = view.iconView
        if (icon == null) {
            view.remove()
            return
        }

        // Without this the icon is clipped to the bounds it started at, and a zoom of three or four
        // times would look like the drawable being cropped rather than the icon coming closer.
        view.clipChildren = false
        view.clipToPadding = false
        (icon.parent as? ViewGroup)?.let {
            it.clipChildren = false
            it.clipToPadding = false
        }

        icon.pivotX = icon.width / 2f
        icon.pivotY = icon.height * ICON_FORK_CENTRE_Y
        icon.translationY = libraryForkCentreY() - forkCentreOnScreen(icon)

        // Durations and interpolators are set per animator, never on the set — an AnimatorSet
        // overrides its children's with its own, which would collapse the fade back onto the
        // growth's timing and undo the whole point of staggering them.
        val growth = zoomToMatchTheLibrarysFork(icon)
        val grow =
            listOf(
                ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, growth),
                ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, growth),
            ).onEach {
                it.duration = SPLASH_EXIT_MILLIS
                it.interpolator = AccelerateDecelerateInterpolator()
            }

        // Last, and overlapping the end of the zoom. This is the fix for both earlier attempts.
        val fade =
            ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0f).apply {
                startDelay = SPLASH_FADE_START_MILLIS
                duration = SPLASH_EXIT_MILLIS - SPLASH_FADE_START_MILLIS
            }

        AnimatorSet().apply {
            playTogether(grow + fade)
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = view.remove()
                },
            )
            start()
        }
    }

    /** Where the fork moulded into the icon currently is, in screen pixels. */
    private fun forkCentreOnScreen(icon: View): Float {
        val position = IntArray(2)
        icon.getLocationOnScreen(position)
        return position[1] + icon.height * ICON_FORK_CENTRE_Y
    }

    /**
     * Where the library's own fork will be: the middle of what is left of the display under the
     * banner and above the system's own bar.
     *
     * Ignores the clip-on pad inset, which lifts the whole scaffold and so the fork with it. Adding
     * that would mean reading a preference and probing the input devices from here to shave a
     * launch animation, and being a little low for one frame of a dissolve is a small price.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun libraryForkCentreY(): Float {
        val metrics = windowManager.currentWindowMetrics
        val bars =
            metrics.windowInsets.getInsets(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars(),
            )
        val density = resources.displayMetrics.density

        val top = bars.top + BANNER_HEIGHT_DP * density
        val bottom = metrics.bounds.height() - bars.bottom
        return (top + bottom) / 2f
    }

    /**
     * How far to zoom so the fork on the icon's screen ends up the size of the fork behind the
     * library.
     *
     * Both forks are a known fraction of what contains them, so this is just the ratio of those
     * two widths. Measured off the view at runtime rather than assumed, because how large the
     * system draws a splash icon is the system's business and has changed between releases.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun zoomToMatchTheLibrarysFork(icon: View): Float {
        val forkOnTheIcon = icon.width * ICON_FORK_WIDTH_FRACTION
        if (forkOnTheIcon <= 0f) return SPLASH_FALLBACK_GROWTH

        val forkInTheLibrary = resources.displayMetrics.widthPixels * IconScreen.FORK_WIDTH_FRACTION
        return (forkInTheLibrary / forkOnTheIcon).coerceIn(SPLASH_MIN_GROWTH, SPLASH_MAX_GROWTH)
    }

    /**
     * Pad buttons navigate; they never leave the app.
     *
     * Both offenders quit from the library: Home (`BUTTON_MODE`) was unhandled outside a game and
     * fell through to the framework, and B arrives as `KEYCODE_BACK` from the pad, which at the
     * root of the back stack finishes the activity. Neither is what you want from a device clipped
     * to the phone — putting a controller down to reopen the app you were just in is absurd.
     *
     * Scoped to events from a gamepad. The phone's own back gesture still leaves the app, because
     * that is the one exit every Android user relies on and breaking it would trap them.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (fromGamePad(event) && handleGamePadKey(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun fromGamePad(event: KeyEvent): Boolean {
        val sources = event.device?.sources ?: return false
        return sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
    }

    /**
     * @return whether the event was ours. Both halves of a press are swallowed together: consuming
     *   only the down leaves the up to reach the framework, which is how the Home button used to
     *   close the menu the instant it opened at Gate 6.
     */
    private fun handleGamePadKey(event: KeyEvent): Boolean {
        val controller = navController ?: return false

        return when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_MODE -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    toggleSettings(controller)
                }
                true
            }

            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    // Deliberately does nothing at the root rather than falling through: "no
                    // button exits the app" is the whole point.
                    controller.popBackStack()
                }
                true
            }

            else -> false
        }
    }

    /** Home opens Settings, and opens it again to leave — symmetric with its behaviour in a game. */
    private fun toggleSettings(controller: NavHostController) {
        val current =
            controller.currentBackStackEntry
                ?.destination
                ?.route
                ?.let { MainRoute.findByRoute(it) }

        if (current == MainRoute.SETTINGS || current?.parent == MainRoute.SETTINGS) {
            controller.popBackStack(MainRoute.SETTINGS.route, true)
        } else {
            // launchSingleTop, because a plain navigate pushed a fresh Settings entry every time.
            // Two presses of Home stacked two of them, and the single pop on the way out landed on
            // the one underneath — which read as "sometimes Home does not back out".
            controller.navigate(MainRoute.SETTINGS.route) { launchSingleTop = true }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MainScreen(navController: NavHostController) {
        AppTheme {
            // The other half of the splash handoff, held until the splash actually starts leaving
            // so the two are seen together. On Android 11 and below there is nothing to wait for
            // and this is just a short fade-in on a cold start.
            val appearance = remember { Animatable(0f) }

            LaunchedEffect(Unit) {
                delay(SPLASH_HANDOFF_TIMEOUT_MILLIS)
                splashHandedOver.value = true
            }

            LaunchedEffect(splashHandedOver.value) {
                if (splashHandedOver.value) {
                    appearance.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(SPLASH_CONTENT_MILLIS, easing = LinearOutSlowInEasing),
                    )
                }
            }

            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination
            val currentRoute =
                currentDestination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME

            LaunchedEffect(currentRoute) {
                mainViewModel.changeRoute(currentRoute)
            }

            val selectedGameState =
                remember {
                    mutableStateOf<Game?>(null)
                }

            val onGameLongClick = { game: Game ->
                selectedGameState.value = game
            }

            val onGameClick = { game: Game ->
                gameInteractor.onGamePlay(game)
            }

            val onGameFavoriteToggle = { game: Game, isFavorite: Boolean ->
                gameInteractor.onFavoriteToggle(game, isFavorite)
            }

            val mainUIState =
                mainViewModel.state
                    .collectAsState(MainViewModel.UiState())
                    .value

            // A clip-on pad covers the bottom of the screen, so the library needs to end above
            // it — not just gameplay. Reserved as scaffold padding rather than by moving anything,
            // so every screen inherits it.
            val clipOnPadInset by rememberClipOnPadInset()

            // ComposeColor, not Color: this file already imports `android.graphics.Color` for the
            // `enableEdgeToEdge` call above, and the two cannot both be `Color` in one file.
            //
            // Black behind everything, so the strip the pad covers is black rather than whatever
            // the window happens to be painted with — which was a cool grey the app's warm palette
            // never contains, visible as a seam under the navigation bar. Black in the light theme
            // too: that part of the screen is behind an opaque piece of plastic, and the honest
            // colour for a screen nobody can see is off.
            Box(modifier = Modifier.fillMaxSize().background(ComposeColor.Black))

            Scaffold(
                // Scale only, no fade. The library has to be fully opaque underneath while the
                // splash dissolves into it, or the crossfade shows the window background through
                // both of them at once.
                modifier =
                    Modifier
                        .scale(SPLASH_CONTENT_START + (1f - SPLASH_CONTENT_START) * appearance.value)
                        .padding(bottom = clipOnPadInset),
                // Drop the bottom inset once the pad's own padding is in play. Scaffold otherwise
                // still reserves room for the system navigation bar — but it is no longer touching
                // the bottom of the screen, so that reservation became a dead strip between the
                // content and the black. Constant height whatever the slider said, because the
                // navigation bar is a constant height, which is exactly how it was spotted.
                contentWindowInsets =
                    if (clipOnPadInset > 0.dp) {
                        ScaffoldDefaults.contentWindowInsets
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    } else {
                        ScaffoldDefaults.contentWindowInsets
                    },
                topBar = {
                    MainTopBar(
                        currentRoute = currentRoute,
                        navController = navController,
                        mainUIState = mainUIState,
                    )
                },
                snackbarHost = { AppMessageHost() },
                containerColor = IconScreen.bottomColour(),
            ) { padding ->
                NavHost(
                    modifier = Modifier.fillMaxSize(),
                    navController = navController,
                    startDestination = MainRoute.HOME.route,
                ) {
                    composable(MainRoute.HOME) {
                        HomeScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        HomeViewModel.Factory(
                                            applicationContext,
                                            retrogradeDb,
                                        ),
                                ),
                            onGameClick = onGameClick,
                            onGameLongClick = onGameLongClick,
                        )
                    }
                    composable(MainRoute.SEARCH) {
                        SearchScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory = SearchViewModel.Factory(retrogradeDb),
                                ),
                            searchQuery = mainUIState.searchQuery,
                            onGameClick = onGameClick,
                            onGameLongClick = onGameLongClick,
                            onGameFavoriteToggle = onGameFavoriteToggle,
                            onSearchQueryChange = { mainViewModel.changeQueryString(it) },
                        )
                    }
                    composable(MainRoute.SAVE_HISTORY) { entry ->
                        val gameId = entry.arguments?.getInt(GAME_ID) ?: return@composable
                        SaveHistoryScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory = SaveHistoryViewModel.Factory(gameId, retrogradeDb, gitHubSaveSync),
                                ),
                            onBack = { navController.popBackStack() },
                            onPlaySave = { gameInteractor.onGameRestart(it) },
                            onPlaySlot = { game, slot -> gameInteractor.onGamePlayFromSlot(game, slot - 1) },
                        )
                    }
                    composable(MainRoute.SETTINGS) {
                        SettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        SettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                            FlowSharedPreferences(
                                                SharedPreferencesHelper.getLegacySharedPreferences(
                                                    applicationContext,
                                                ),
                                            ),
                                        ),
                                ),
                            navController = navController,
                        )
                    }
                    composable(MainRoute.SETTINGS_DIAGNOSTICS) {
                        DiagnosticsScreen(
                            modifier = Modifier.padding(padding),
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MainRoute.SETTINGS_RUMBLE_AND_TILT) {
                        RumbleAndTiltScreen(
                            modifier = Modifier.padding(padding),
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(MainRoute.SETTINGS_ADVANCED) {
                        AdvancedSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        AdvancedSettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                        ),
                                ),
                            navController = navController,
                        )
                    }
                    composable(MainRoute.SETTINGS_BIOS) {
                        BiosScreen(
                            modifier = Modifier.padding(padding),
                            onBack = { navController.popBackStack() },
                            viewModel =
                                viewModel(
                                    factory = BiosSettingsViewModel.Factory(biosManager),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_INPUT_DEVICES) {
                        InputDevicesSettingsScreen(
                            modifier = Modifier.padding(padding),
                            onBack = { navController.popBackStack() },
                            viewModel =
                                viewModel(
                                    factory =
                                        InputDevicesSettingsViewModel.Factory(
                                            applicationContext,
                                            inputDeviceManager,
                                        ),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_SAVE_SYNC) {
                        SaveSyncSettingsScreen(
                            modifier = Modifier.padding(padding),
                            onBack = { navController.popBackStack() },
                            viewModel =
                                viewModel(
                                    factory =
                                        SaveSyncSettingsViewModel.Factory(
                                            application,
                                            saveSyncManager,
                                        ),
                                ),
                            gitHubViewModel =
                                viewModel(
                                    factory = GitHubSyncViewModel.Factory(application, gitHubSaveSync),
                                ),
                        )
                    }
                }
            }

            MainGameContextActions(
                selectedGameState = selectedGameState,
                shortcutSupported = gameInteractor.supportShortcuts(),
                hasSaveHistory = mainUIState.hasSaveHistory,
                onGamePlay = { gameInteractor.onGamePlay(it) },
                onGameRestart = { gameInteractor.onGameRestart(it) },
                onSaveHistory = { navController.navigateToSaveHistory(it.id) },
                onFavoriteToggle = { game: Game, isFavorite: Boolean ->
                    gameInteractor.onFavoriteToggle(game, isFavorite)
                },
                onCreateShortcut = { gameInteractor.onCreateShortcut(it) },
            )
        }
    }

    override fun activity(): Activity = this

    override fun isBusy(): Boolean = mainViewModel.state.value.operationInProgress ?: false

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            BaseGameActivity.REQUEST_PLAY_GAME -> {
                GlobalScope.safeLaunch {
                    gameLaunchTaskHandler.handleGameFinish(
                        true,
                        this@MainActivity,
                        resultCode,
                        data,
                    )
                }
            }
        }
    }

    @dagger.Module
    abstract class Module {
        @dagger.Module
        companion object {
            @Provides
            @PerActivity
            @JvmStatic
            fun settingsInteractor(
                activity: MainActivity,
                directoriesManager: DirectoriesManager,
            ) = SettingsInteractor(activity, directoriesManager)

            @Provides
            @PerActivity
            @JvmStatic
            fun gameInteractor(
                activity: MainActivity,
                retrogradeDb: RetrogradeDatabase,
                shortcutsGenerator: ShortcutsGenerator,
                gameLauncher: GameLauncher,
            ) = GameInteractor(activity, retrogradeDb, false, shortcutsGenerator, gameLauncher)
        }
    }
}
