package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R

/**
 * Where the library puts "Select ROM Directory": 16dp of list padding plus half a button's height,
 * less half a line of text to line the two up by their middles rather than their tops.
 *
 * Written as the sum it is, so it still lines up if the list padding is ever changed.
 */
private val EMPTY_TEXT_TOP = 16.dp + (40.dp - 24.dp) / 2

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
            modifier = Modifier.padding(top = EMPTY_TEXT_TOP, start = 16.dp, end = 16.dp),
        )
    }
}
