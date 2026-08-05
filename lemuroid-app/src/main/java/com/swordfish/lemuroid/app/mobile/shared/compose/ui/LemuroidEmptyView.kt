package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R

/**
 * Where the library puts its "Select ROM directory" button: 16dp of list padding plus half a
 * button's height, less half a line of `labelLarge` — the style a button's label uses, so the two
 * line up by their middles and the arithmetic is exact rather than approximate.
 *
 * Written as the sum it is, so it still lines up if the list padding is ever changed.
 */
private val EMPTY_TEXT_TOP = 16.dp + (40.dp - 20.dp) / 2

/**
 * Just the words, at the top of the screen rather than the middle of it.
 *
 * Centred, it landed squarely on the fork drawn behind these screens and the two read as one
 * muddled thing. Up here it sits exactly where the empty library's button sits, so the two empty
 * states say their piece in the same place — and the fork is left whole.
 *
 * No button around it: there is nothing to press, and a ring would promise otherwise.
 */
@Composable
fun LemuroidEmptyView(
    modifier: Modifier = Modifier,
    text: String = stringResource(id = R.string.empty_view_default),
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
            // The button's own style and colour, not the theme's. `onScreenColour` is a fixed
            // near-black in both themes, which is what the amber needs — the default text colour
            // follows the theme and went pale on the dark one, where the button did not.
            style = MaterialTheme.typography.labelLarge,
            color = IconScreen.onScreenColour(),
            modifier = Modifier.padding(top = EMPTY_TEXT_TOP, start = 16.dp, end = 16.dp),
        )
    }
}
