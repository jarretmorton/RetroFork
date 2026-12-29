package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The amber of the screen on the app icon, for the surfaces that are meant to *be* that screen.
 *
 * Started as `primaryContainer`, which was too pale against the launcher icon, then as the icon's
 * exact values, which were too saturated to sit behind cover art. These are a step lighter than
 * the icon in both themes — chosen from a mockup — so the resemblance is carried by the hue and the
 * top-to-bottom fall rather than by an exact match.
 *
 * Dark is genuinely lighter than a dark theme's surface would be. That is deliberate: this is a
 * lit screen set into a dark body, so the two do not want to be the same brightness.
 */
object IconScreen {
    /**
     * What the fork spans across the width it is drawn in.
     *
     * Shared with the splash handoff, which zooms the icon until the fork moulded into it is this
     * size too — so the number has to be one number.
     */
    const val FORK_WIDTH_FRACTION = 0.44f

    private val LIGHT_TOP = Color(0xFFFFCB69)
    private val LIGHT_BOTTOM = Color(0xFFFCB24A)
    private val DARK_TOP = Color(0xFFC8902C)
    private val DARK_BOTTOM = Color(0xFFAA741C)

    /**
     * The watermark, and anything else drawn *on* the screen rather than over it.
     *
     * Darker than the background in both themes, which is how the icon draws its own fork — a
     * deeper amber over the screen, never a lighter one. The dark theme used to take this from
     * `primary`, which is a *bright* amber there, so the mark came out lighter than what it sat on
     * and read as a smudge of light rather than as an engraving.
     */
    private val LIGHT_MARK = Color(0xFF8A4E00)
    private val DARK_MARK = Color(0xFF4A2800)

    /** Text on the screen. Near-black in both, the backgrounds now being light enough to need it. */
    private val ON_SCREEN = Color(0xFF261901)

    @Composable
    fun brush(): Brush =
        Brush.verticalGradient(
            if (isDark()) listOf(DARK_TOP, DARK_BOTTOM) else listOf(LIGHT_TOP, LIGHT_BOTTOM),
        )

    /** What the gradient ends on, for the strip under the page that the system bar floats over. */
    @Composable
    fun bottomColour(): Color = if (isDark()) DARK_BOTTOM else LIGHT_BOTTOM

    @Composable
    fun markColour(): Color = if (isDark()) DARK_MARK else LIGHT_MARK

    @Composable
    fun onScreenColour(): Color = ON_SCREEN

    /** Behind the marks on a cover. The same in both themes, because the covers are. */
    fun badgeColour(): Color = ON_SCREEN.copy(alpha = 0.9f)

    fun onBadgeColour(): Color = LIGHT_TOP

    // From the surface's own lightness rather than isSystemInDarkTheme(), because the app has its
    // own Follow system / Light / Dark setting and this has to agree with whichever won.
    @Composable
    private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.red < 0.5f
}
