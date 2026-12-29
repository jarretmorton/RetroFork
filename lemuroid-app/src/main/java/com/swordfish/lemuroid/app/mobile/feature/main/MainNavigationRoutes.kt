package com.swordfish.lemuroid.app.mobile.feature.main

import androidx.activity.OnBackPressedDispatcher
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.RetroForkIcons

fun NavGraphBuilder.composable(
    route: MainRoute,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    this.composable(route = route.route, arguments = route.arguments, content = content)
}

fun NavController.navigateToRoute(route: MainRoute) {
    this.navigate(route.route)
}

fun NavController.navigateToSaveHistory(gameId: Int) {
    this.navigate(MainRoute.SAVE_HISTORY.route.replace("{$GAME_ID}", gameId.toString()))
}

/** The argument of [MainRoute.SAVE_HISTORY]. */
const val GAME_ID = "gameId"

enum class MainRoute(
    val route: String,
    @StringRes val titleId: Int,
    val parent: MainRoute? = null,
    val arguments: List<NamedNavArgument> = emptyList(),
) {
    // The library. Favorites, Systems and Search used to be pages of their own; all are part of
    // this screen now, so none needs a route.
    HOME(
        route = "home",
        titleId = R.string.title_home,
    ),
    SAVE_HISTORY(
        route = "savehistory/{$GAME_ID}",
        titleId = R.string.save_history,
        parent = HOME,
        arguments = listOf(navArgument(GAME_ID) { type = NavType.IntType }),
    ),

    // Its pages name it as their parent, which keeps the gear lit the whole way down.
    SETTINGS(
        route = "settings/home",
        titleId = R.string.title_settings,
    ),
    SETTINGS_ADVANCED(
        route = "settings/advanced",
        titleId = R.string.settings_title_advanced_settings,
        parent = SETTINGS,
    ),
    SETTINGS_BIOS(
        route = "settings/bios",
        titleId = R.string.settings_title_display_bios_info,
        parent = SETTINGS,
    ),
    SETTINGS_INPUT_DEVICES(
        route = "settings/inputdevices",
        titleId = R.string.settings_title_gamepad_settings,
        parent = SETTINGS,
    ),
    SETTINGS_SAVE_SYNC(
        route = "settings/savesync",
        titleId = R.string.save_sync_title,
        parent = SETTINGS,
    ),
    SETTINGS_DIAGNOSTICS(
        route = "settings/diagnostics",
        titleId = R.string.settings_title_diagnostics,
        parent = SETTINGS,
    ),
    SETTINGS_RUMBLE_AND_TILT(
        route = "settings/rumbleandtilt",
        titleId = R.string.settings_title_rumble_and_tilt,
        parent = SETTINGS,
    ),
    ;

    val root = root()

    private fun root(): MainRoute {
        return parent?.root() ?: this
    }

    companion object {
        fun findByRoute(route: String): MainRoute {
            return values().first { it.route == route }
        }
    }
}

/** The banner's buttons, in order: the library is the start, and settings is always last. */
enum class MainNavigationRoutes(
    val route: MainRoute,
    @StringRes val titleId: Int,
    val icon: ImageVector,
) {
    HOME(MainRoute.HOME, R.string.title_home, RetroForkIcons.Library),
    SETTINGS(MainRoute.SETTINGS, R.string.title_settings, RetroForkIcons.Settings),
}

/**
 * Back for a pad's button: closes what is open or goes up a page, and does nothing in the library,
 * because no button on the pad leaves the app.
 *
 * It asks whoever handles Back rather than popping the navigation itself. That missed the library's
 * search, and in the library it popped the last page: the screen still showed it, but the
 * navigation was empty, and B then no longer led out of Settings.
 */
internal fun OnBackPressedDispatcher.goBackInsideTheApp() {
    if (hasEnabledCallbacks()) onBackPressed()
}
