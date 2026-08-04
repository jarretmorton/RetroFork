package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Icons the Material set does not have.
 *
 * Hand-built `ImageVector`s rather than vector drawables in `res/`, because the navigation
 * destinations hold their icons as constants and `vectorResource` is composable — an XML asset
 * would have forced every call site to become one.
 *
 * Note the `vector.path` import: `path` is a top-level extension on `ImageVector.Builder` rather
 * than a member of it, so it does not come along with the `ImageVector` import. Dropping it fails
 * with "Unresolved reference 'path'" — the same trap as `WindowInsets.systemBars` at build 95.
 */
object RetroForkIcons {
    /**
     * Half the arm's width, half its length, and the corner radius, on Material's 24dp grid.
     *
     * The arm is 7.6 across a 21 span — the same 0.36 ratio as the D-pad moulded into the app
     * icon. The first version was half as wide again and read as squat next to it.
     */
    private const val ARM = 3.8f
    private const val REACH = 10.5f
    private const val RADIUS = 2.5f

    /**
     * Thick enough to hold its own beside the settings gear, thin enough that the arms stay open:
     * the hollow ends up half the arm's width, which is the ratio the mockup was drawn at.
     */
    private const val STROKE = 1.9f

    val DpadFilled: ImageVector by lazy {
        builder("DpadFilled")
            .path(fill = SolidColor(Color.Black)) {
                cross(ARM, REACH, RADIUS)
            }
            .build()
    }

    val DpadOutlined: ImageVector by lazy {
        builder("DpadOutlined")
            .path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                cross(ARM, REACH, RADIUS)
                cross(ARM - STROKE, REACH - STROKE, 0.6f)
            }
            .build()
    }

    private fun builder(name: String) =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
}

/**
 * A plus with rounded tips, drawn clockwise from the top-left of the upright arm.
 *
 * Only the eight outer corners are rounded; the four where the arms meet stay square, which is how
 * a moulded D-pad actually looks. Two of these with even-odd filling give the hollow variant.
 */
private fun PathBuilder.cross(
    arm: Float,
    reach: Float,
    radius: Float,
) {
    val c = 12f
    moveTo(c - arm + radius, c - reach)
    lineTo(c + arm - radius, c - reach)
    arcToRelative(radius, radius, 0f, false, true, radius, radius)
    lineTo(c + arm, c - arm)
    lineTo(c + reach - radius, c - arm)
    arcToRelative(radius, radius, 0f, false, true, radius, radius)
    lineTo(c + reach, c + arm - radius)
    arcToRelative(radius, radius, 0f, false, true, -radius, radius)
    lineTo(c + arm, c + arm)
    lineTo(c + arm, c + reach - radius)
    arcToRelative(radius, radius, 0f, false, true, -radius, radius)
    lineTo(c - arm + radius, c + reach)
    arcToRelative(radius, radius, 0f, false, true, -radius, -radius)
    lineTo(c - arm, c + arm)
    lineTo(c - reach + radius, c + arm)
    arcToRelative(radius, radius, 0f, false, true, -radius, -radius)
    lineTo(c - reach, c - arm + radius)
    arcToRelative(radius, radius, 0f, false, true, radius, -radius)
    lineTo(c - arm, c - arm)
    lineTo(c - arm, c - reach + radius)
    arcToRelative(radius, radius, 0f, false, true, radius, -radius)
    close()
}
