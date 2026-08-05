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
import android.view.animation.DecelerateInterpolator
import android.window.SplashScreenView
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.home.HomeScreen
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.search.SearchScreen
import com.swordfish.lemuroid.app.mobile.feature.search.SearchViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.diagnostics.DiagnosticsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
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
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.PerActivity
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.EmulationTreeMigration
import dagger.Provides
import de.charlex.compose.material3.HtmlText
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import javax.inject.Inject

/**
 * How the splash hands over to the library. See [MainActivity.openOutOfSplash].
 *
 * The first attempt was on an accelerate curve, which reads as "starts to grow, then jumps": an
 * accelerating fade holds the splash near-opaque for most of its length and then drops it all at
 * once. Decelerating puts the movement at the front and lets it settle.
 */
private const val SPLASH_EXIT_MILLIS = 420L

/**
 * The fade is deliberately much shorter than the growth. Clearing the splash early is what buys
 * the overlap: the icon carries on growing out through a screen that is already showing the
 * library rising underneath, instead of the two happening one after the other.
 *
 * Everything here is shorter than it was, because the handoff was still reading as late. Note what
 * these numbers cannot touch: *when* the handoff begins is the system's call, made when the app's
 * first frame is ready. All this controls is how quickly it is over once it starts.
 */
private const val SPLASH_FADE_MILLIS = 160L
private const val SPLASH_ICON_GROWTH = 1.5f
private const val SPLASH_CONTENT_MILLIS = 620
private const val SPLASH_CONTENT_START = 0.94f

/** Never leave the library invisible if the exit listener somehow does not arrive. */
private const val SPLASH_HANDOFF_TIMEOUT_MILLIS = 1500L

@OptIn(DelicateCoroutinesApi::class)
class MainActivity : RetrogradeComponentActivity(), BusyActivity {
    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    @Inject
    lateinit var gameInteractor: GameInteractor

    @Inject
    lateinit var biosManager: BiosManager

    @Inject
    lateinit var coresSelection: CoresSelection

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
        MainViewModel.Factory(applicationContext, saveSyncManager)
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
     * is called, so this owns the handoff: the icon grows and fades while the library, which is
     * already laid out underneath, comes up from slightly small. The two halves are timed to match
     * — see the entrance in [MainScreen].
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

        // Durations are set per animator, never on the set — an AnimatorSet duration overrides its
        // children's and would collapse the fade and the growth back into one length.
        val grow =
            listOf(
                ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, SPLASH_ICON_GROWTH),
                ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, SPLASH_ICON_GROWTH),
            ).onEach { it.duration = SPLASH_EXIT_MILLIS }

        val fade =
            ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0f).apply {
                duration = SPLASH_FADE_MILLIS
            }

        AnimatorSet().apply {
            playTogether(grow + fade)
            interpolator = DecelerateInterpolator()
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = view.remove()
                },
            )
            start()
        }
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

            val infoDialogDisplayed =
                remember {
                    mutableStateOf(false)
                }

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

            val onHelpPressed = {
                infoDialogDisplayed.value = true
            }

            val mainUIState =
                mainViewModel.state
                    .collectAsState(MainViewModel.UiState())
                    .value

            // A clip-on pad covers the bottom of the screen, so the library needs to end above
            // it — not just gameplay. Reserved as scaffold padding rather than by moving anything,
            // so every screen inherits it and the bottom navigation bar stays reachable.
            val clipOnPadInset by rememberClipOnPadInset()

            Scaffold(
                modifier =
                    Modifier
                        .alpha(appearance.value)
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
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                        onUpdateQueryString = { mainViewModel.changeQueryString(it) },
                    )
                },
                bottomBar = { MainNavigationBar(currentRoute, navController) },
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
                                            coresSelection,
                                        ),
                                ),
                            onGameClick = onGameClick,
                            onGameLongClick = onGameLongClick,
                            onOpenCoreSelection = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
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
                            onResetSearchQuery = { mainViewModel.changeQueryString("") },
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
                                            saveSyncManager,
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
                        DiagnosticsScreen(modifier = Modifier.padding(padding))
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
                            viewModel =
                                viewModel(
                                    factory = BiosSettingsViewModel.Factory(biosManager),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_CORES_SELECTION) {
                        CoresSelectionScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        CoresSelectionViewModel.Factory(
                                            applicationContext,
                                            coresSelection,
                                        ),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_INPUT_DEVICES) {
                        InputDevicesSettingsScreen(
                            modifier = Modifier.padding(padding),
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
                            viewModel =
                                viewModel(
                                    factory =
                                        SaveSyncSettingsViewModel.Factory(
                                            application,
                                            saveSyncManager,
                                        ),
                                ),
                        )
                    }
                }
            }

            MainGameContextActions(
                selectedGameState = selectedGameState,
                shortcutSupported = gameInteractor.supportShortcuts(),
                onGamePlay = { gameInteractor.onGamePlay(it) },
                onGameRestart = { gameInteractor.onGameRestart(it) },
                onFavoriteToggle = { game: Game, isFavorite: Boolean ->
                    gameInteractor.onFavoriteToggle(game, isFavorite)
                },
                onCreateShortcut = { gameInteractor.onCreateShortcut(it) },
            )

            if (infoDialogDisplayed.value) {
                val message =
                    remember {
                        val systemFolders =
                            SystemID.values()
                                .joinToString(", ") { "<i>${it.dbname}</i>" }

                        getString(R.string.lemuroid_help_content)
                            .replace("\$SYSTEMS", systemFolders)
                    }

                AlertDialog(
                    text = { HtmlText(text = message) },
                    onDismissRequest = { infoDialogDisplayed.value = false },
                    confirmButton = { },
                )
            }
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
