package com.swordfish.lemuroid.app.mobile.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.IconScreen
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.RetroForkIcons
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.text.Normalizer

private val BUTTON_SIZE = 44.dp
private val BAR_HEIGHT = 40.dp

private val ACCENTS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")

/** The games with every word of [query] somewhere in their title, whatever the case and accents. */
internal fun searchGames(
    games: List<Game>,
    query: String,
): List<Game> {
    val words = query.searchable().split(SPACES).filter { it.isNotEmpty() }
    return games.filter { game ->
        val title = game.title.searchable()
        words.all { it in title }
    }
}

private fun String.searchable() = Normalizer.normalize(this, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

/**
 * The library's first heading, with the search at its right end: a magnifier that opens a bar
 * towards the heading and becomes the X that closes it, as in HarkenJot.
 *
 * @param query what is searched for, or null while the search is closed.
 * @param padKeyboard the state of the app's own keyboard, or null where Android's is used.
 */
@Composable
internal fun SearchHeading(
    title: String,
    query: String?,
    onQueryChange: (String?) -> Unit,
    padKeyboard: MutableState<Boolean>? = null,
    buttonFocus: FocusRequester = remember { FocusRequester() },
) {
    val openness by animateFloatAsState(if (query == null) 0f else 1f, label = "SearchBar")

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = BUTTON_SIZE).padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Both headings are laid out, so that the bar keeps its width when one replaces the other.
        val showsResults = !query.isNullOrBlank()
        Box {
            Heading(title, isShown = !showsResults)
            Heading(stringResource(R.string.library_search_results), isShown = showsResults)
        }

        BoxWithConstraints(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            val surface = MaterialTheme.colorScheme.surface
            Row(
                modifier =
                    Modifier
                        .width(BUTTON_SIZE + (maxWidth - BUTTON_SIZE) * openness)
                        .height(BUTTON_SIZE)
                        .padding(vertical = (BUTTON_SIZE - BAR_HEIGHT) / 2)
                        .clip(CircleShape)
                        .background(if (openness > 0f) surface else Color.Transparent),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (query != null) {
                    val field = Modifier.weight(1f).padding(start = 16.dp)
                    if (padKeyboard == null) {
                        SearchField(query, onQueryChange, field)
                    } else {
                        PadSearchField(query, isTyping = padKeyboard.value, field) { padKeyboard.value = true }
                    }
                }
                SearchButton(isOpen = query != null, isOnBar = openness > 0f, buttonFocus) {
                    onQueryChange(if (query == null) "" else null)
                }
            }
        }
    }
}

/** Near-black in both themes, because both backgrounds are amber. */
@Composable
internal fun Heading(
    title: String,
    modifier: Modifier = Modifier,
    isShown: Boolean = true,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = IconScreen.onScreenColour(),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (isShown) modifier else modifier.alpha(0f).clearAndSetSemantics {},
    )
}

@Composable
private fun SearchButton(
    isOpen: Boolean,
    isOnBar: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(BUTTON_SIZE).focusRequester(focusRequester)) {
        Icon(
            imageVector = if (isOpen) RetroForkIcons.Close else RetroForkIcons.Search,
            contentDescription =
                stringResource(if (isOpen) R.string.library_search_close else R.string.game_page_search_suggestion),
            tint = if (isOnBar) MaterialTheme.colorScheme.onSurface else IconScreen.onScreenColour(),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val colours = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    val hint = stringResource(R.string.game_page_search_suggestion)

    // Not when coming back from a game to its results, which the keyboard would cover.
    LaunchedEffect(Unit) {
        if (query.isEmpty()) focusRequester.requestFocus()
    }

    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focusRequester).semantics { contentDescription = hint },
        textStyle = style.copy(color = colours.onSurface),
        cursorBrush = SolidColor(colours.primary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) SearchHint(hint)
                field()
            }
        },
    )
}

@Composable
private fun SearchHint(hint: String) =
    Text(
        text = hint,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        softWrap = false,
        modifier = Modifier.clearAndSetSemantics {},
    )

/**
 * What [PadKeyboard] has typed. Not a text field, because one with the focus brings up Android's
 * keyboard. A tap brings back the app's own after Done.
 */
@Composable
private fun PadSearchField(
    query: String,
    isTyping: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val hint = stringResource(R.string.game_page_search_suggestion)
    Row(
        modifier =
            modifier
                .fillMaxHeight()
                .clickable(onClick = onClick)
                .semantics { contentDescription = hint },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (query.isNotEmpty()) {
            Text(
                text = query,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                // Backwards, so that the end of a long one is what shows.
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .horizontalScroll(rememberScrollState(), enabled = false, reverseScrolling = true),
            )
        }
        if (isTyping) {
            Box(Modifier.padding(horizontal = 1.dp).size(2.dp, 18.dp).background(MaterialTheme.colorScheme.primary))
        }
        if (query.isEmpty()) SearchHint(hint)
    }
}
