package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The line icons every app in the family shares: a 24 grid, a 1.75 stroke, round caps and joins.
 *
 * The path data is RockID's and Addonaut's, and the trash DinnerCart's, unchanged. Play is
 * HarkenJot's shape, drawn as a line. Change an icon in all the apps or in none.
 *
 * Hand-built `ImageVector`s rather than drawables, because the navigation destinations hold their
 * icons as constants and `vectorResource` is composable.
 */
object RetroForkIcons {
    val Library: ImageVector by lazy {
        lineIcon("Library", "M4.5 4.5v15M8.5 7.5v12M12.5 6v13.5M15.8 6.6l4 13")
    }

    val Search: ImageVector by lazy {
        lineIcon("Search", circle(10.5f, 10.5f, 6.2f) + "M15.2 15.2 20 20")
    }

    val Close: ImageVector by lazy {
        lineIcon("Close", "M6 6l12 12M18 6 6 18")
    }

    val Backspace: ImageVector by lazy {
        lineIcon(
            "Backspace",
            "M9 6h11a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H9l-5-5a1.5 1.5 0 0 1 0-2ZM12 10l4 4M16 10l-4 4",
        )
    }

    val Settings: ImageVector by lazy {
        lineIcon("Settings", GEAR + circle(12f, 12f, 3.2f))
    }

    val Play: ImageVector by lazy {
        lineIcon("Play", "M8 5v14l11-7Z")
    }

    /** An in-game save, on a cover. */
    val Disk: ImageVector by lazy {
        lineIcon(
            "Disk",
            "M5 4h11l4 4v11a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1ZM8 4v5h7V4M8 20v-6h8v6",
        )
    }

    /** A state slot, on a cover. */
    val Bookmark: ImageVector by lazy {
        lineIcon("Bookmark", "M7 4h10a1 1 0 0 1 1 1v15l-6-4-6 4V5a1 1 0 0 1 1-1Z")
    }

    val Trash: ImageVector by lazy {
        lineIcon(
            "Trash",
            "M4.5 7h15M9.5 7V5.2a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1V7" +
                "M6.5 7l.9 11.6a1.5 1.5 0 0 0 1.5 1.4h6.2a1.5 1.5 0 0 0 1.5-1.4L17.5 7M10.2 10.8v5.6M13.8 10.8v5.6",
        )
    }

    private const val STROKE = 1.75f

    private const val GEAR =
        "M19.05 10.12 L21.28 10.50 L21.28 13.50 L19.05 13.88 L18.32 15.66 L19.62 17.50 " +
            "L17.50 19.62 L15.66 18.32 L13.88 19.05 L13.50 21.28 L10.50 21.28 L10.12 19.05 " +
            "L8.34 18.32 L6.50 19.62 L4.38 17.50 L5.68 15.66 L4.95 13.88 L2.72 13.50 " +
            "L2.72 10.50 L4.95 10.12 L5.68 8.34 L4.38 6.50 L6.50 4.38 L8.34 5.68 " +
            "L10.12 4.95 L10.50 2.72 L13.50 2.72 L13.88 4.95 L15.66 5.68 L17.50 4.38 " +
            "L19.62 6.50 L18.32 8.34 Z"

    private fun circle(
        x: Float,
        y: Float,
        r: Float,
    ) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

    private fun lineIcon(
        name: String,
        pathData: String,
    ): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(pathData),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
