package com.swordfish.lemuroid.app.mobile.feature.main

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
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

    // Settings is a bottom-navigation destination now, so it keeps the bar the whole way down —
    // the same as SYSTEM_GAMES under SYSTEMS. A tab that vanished the moment you opened one of its
    // own pages would read as a bug.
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

enum class MainNavigationRoutes(
    val route: MainRoute,
    @StringRes val titleId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    // A D-pad and a gear, side by side, are a controller's face — which is the joke, and also why
    // the bottom bar being down to two destinations turned out to be a feature.
    HOME(
        MainRoute.HOME,
        R.string.title_home,
        RetroForkIcons.DpadFilled,
        RetroForkIcons.DpadOutlined,
    ),
    SETTINGS(MainRoute.SETTINGS, R.string.title_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}
