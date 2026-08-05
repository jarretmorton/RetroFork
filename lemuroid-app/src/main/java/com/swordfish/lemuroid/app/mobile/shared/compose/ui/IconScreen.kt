package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The amber of the screen on the app icon, for the surfaces that are meant to *be* that screen.
 *
 * `primaryContainer` was the first attempt and it was too pale: side by side with the launcher icon
 * the two ambers plainly did not match. These are the icon's own values, the same gradient and the
 * same direction — see `tools/gen_icons.py`, and `CoverUtils`, which uses them for missing cover
 * art.
 *
 * Dark is the same gradient turned down rather than a different colour, which is what a backlit
 * screen does in the dark. Running the icon's full brightness in dark mode would defeat the point
 * of dark mode; the hue and the top-to-bottom fall are what carry the resemblance.
 */
object IconScreen {
    private val LIGHT_TOP = Color(0xFFFFB52E)
    private val LIGHT_BOTTOM = Color(0xFFF2900C)
    private val DARK_TOP = Color(0xFF7A5200)
    private val DARK_BOTTOM = Color(0xFF5E3B00)

    @Composable
    fun brush(): Brush {
        // From the surface's own lightness rather than isSystemInDarkTheme(), because the app has
        // its own Follow system / Light / Dark setting and this has to agree with whichever won.
        val dark = MaterialTheme.colorScheme.surface.red < 0.5f

        return Brush.verticalGradient(
            if (dark) listOf(DARK_TOP, DARK_BOTTOM) else listOf(LIGHT_TOP, LIGHT_BOTTOM),
        )
    }
}
