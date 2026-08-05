package com.swordfish.lemuroid.app.mobile.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberClipOnPadInset

/** The moulded recess each button sits in, and the glyph inside it. */
private val WELL_SIZE = 48.dp
private val GLYPH_SIZE = 26.dp

/**
 * Two round buttons in their wells: a D-pad and a gear, which is a controller's face.
 *
 * Always on. Settings used to hide it, which was defensible while settings was a top-bar button;
 * now that it is one of the two destinations, the bar has to stay for it to be a destination at
 * all.
 */
@Composable
fun MainNavigationBar(
    currentRoute: MainRoute?,
    navController: NavHostController,
) {
    // NavigationBar reserves room for the system navigation bar inside itself. With a clip-on pad
    // the whole scaffold is lifted off the bottom of the screen, so that reservation becomes a band
    // of dead cream below the icons — the same class of bug as the one in the scaffold's content
    // insets, in the one place that fix could not reach.
    val clipOnPadInset by rememberClipOnPadInset()

    NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        windowInsets =
            if (clipOnPadInset > 0.dp) {
                WindowInsets(0)
            } else {
                NavigationBarDefaults.windowInsets
            },
    ) {
        MainNavigationRoutes.values().forEach { destination ->
            val isSelected = currentRoute?.root == destination.route
            val iconDrawable = if (isSelected) destination.selectedIcon else destination.unselectedIcon

            NavigationBarItem(
                icon = {
                    // The well is drawn here rather than left to the item's own indicator, because
                    // an indicator only exists while its item is selected and this one has to be
                    // there either way: it is the moulding a face button sits in, not a highlight.
                    Box(
                        modifier =
                            Modifier
                                .size(WELL_SIZE)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = CircleShape,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = iconDrawable,
                            contentDescription = stringResource(destination.titleId),
                            modifier = Modifier.size(GLYPH_SIZE),
                        )
                    }
                },
                // No label: the top bar already names the destination, and dropping it lets the
                // item centre its icon, which is what makes the two wells read as a controller's
                // face rather than as two labelled tabs.
                label = null,
                selected = isSelected,
                // Selected and unselected share one colour, so the only thing that changes is
                // whether the glyph is filled. A face button does not light up when you press it;
                // it is the same moulding either way, and the D-pad's solid centre says plainly
                // enough which of the two you are on.
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = Color.Transparent,
                    ),
                onClick = {
                    navController.navigate(destination.route.route) {
                        // Pop up to the start destination of the graph to
                        // avoid building up a large stack of destinations
                        // on the back stack as users select items
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = false
                        }
                        // Avoid multiple copies of the same destination when
                        // reselecting the same item
                        launchSingleTop = true
                        // Restore state when reselecting a previously selected item
                        restoreState = false
                    }
                },
            )
        }
    }
}
