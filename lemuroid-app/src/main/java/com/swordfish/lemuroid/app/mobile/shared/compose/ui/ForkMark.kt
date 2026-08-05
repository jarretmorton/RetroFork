package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.swordfish.lemuroid.R

/** What the fork spans across the icon's screen, so it is the same size relative to its container. */
private const val WIDTH_FRACTION = 0.44f

/**
 * The fork from the app icon, drawn large.
 *
 * Sits behind the library and behind search, on the amber both of those screens are painted with,
 * in a deeper amber than the background — engraved on the screen rather than glowing on it, which
 * is how the icon draws its own.
 *
 * A single mark rather than a repeating texture, and the two were mocked against each other: on a
 * still screenshot the cards cover most of a single glyph and it reads as a smudge, whereas a
 * pattern survives being partly covered. The bet is that this stops being true once it moves — a
 * fixed mark with content sliding over it reveals itself as you scroll, which no screenshot can
 * show.
 */
@Composable
fun ForkMark(
    modifier: Modifier = Modifier,
    alpha: Float = 0.14f,
) {
    Image(
        painter = painterResource(id = R.drawable.ic_retrofork_fork),
        contentDescription = null,
        modifier = modifier.fillMaxWidth(WIDTH_FRACTION),
        contentScale = ContentScale.FillWidth,
        alpha = alpha,
        colorFilter = ColorFilter.tint(IconScreen.markColour()),
    )
}
