package com.swordfish.lemuroid.app.mobile.feature.main

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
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

enum class MainRoute(
    val route: String,
    @StringRes val titleId: Int,
    val parent: MainRoute? = null,
    val arguments: List<NamedNavArgument> = emptyList(),
) {
    // The library. Favorites and Systems used to be tabs of their own; both are rows of this
    // screen now, so neither needs a route.
    HOME(
        route = "home",
        titleId = R.string.title_home,
    ),
    SEARCH(
        route = "search",
        titleId = R.string.title_search,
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
        titleId = R.string.settings_title_save_sync,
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
    SEARCH(MainRoute.SEARCH, R.string.title_search, RetroForkIcons.Search),
    SETTINGS(MainRoute.SETTINGS, R.string.title_settings, RetroForkIcons.Settings),
}
