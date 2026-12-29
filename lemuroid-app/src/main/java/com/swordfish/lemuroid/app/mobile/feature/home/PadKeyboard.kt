package com.swordfish.lemuroid.app.mobile.feature.home

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.RetroForkIcons
import kotlin.math.abs

private val KEY_HEIGHT = 44.dp

internal sealed interface PadKey {
    /** Of the ten that make up the width of the keyboard. */
    val width: Float

    data class Character(val character: Char) : PadKey {
        override val width = 1f
    }

    data object OtherPage : PadKey {
        override val width = 1.7f
    }

    data object Space : PadKey {
        override val width = 4.4f
    }

    data object Delete : PadKey {
        override val width = 1.7f
    }

    data object Done : PadKey {
        override val width = 2.2f
    }
}

/** Where the highlight is. */
internal data class KeyPosition(val row: Int, val column: Int)

internal object PadKeyboardLayout {
    private val LAST_ROW = listOf(PadKey.OtherPage, PadKey.Space, PadKey.Delete, PadKey.Done)

    val LETTERS = page("qwertyuiop", "asdfghjkl", "zxcvbnm")
    val SYMBOLS = page("1234567890", "-':.,!?&()", "/+#*@%=")

    /** The middle of the letters. */
    val START = KeyPosition(1, 4)

    private fun page(vararg rows: String): List<List<PadKey>> =
        rows.map { row -> row.map { PadKey.Character(it) } } + listOf(LAST_ROW)

    /** The empty space before a row, which is centred. */
    fun margin(row: List<PadKey>): Float = (10f - row.map { it.width }.sum()) / 2

    /** The key one step away, or null past the edge. Up and down go to the key that is nearest. */
    fun move(
        page: List<List<PadKey>>,
        from: KeyPosition,
        rows: Int,
        columns: Int,
    ): KeyPosition? {
        val row = page.getOrNull(from.row + rows) ?: return null
        if (rows == 0) return KeyPosition(from.row, from.column + columns).takeIf { it.column in row.indices }
        val centre = centre(page[from.row], from.column)
        return KeyPosition(from.row + rows, row.indices.minBy { abs(centre(row, it) - centre) })
    }

    private fun centre(
        row: List<PadKey>,
        column: Int,
    ): Float = margin(row) + row.take(column).map { it.width }.sum() + row[column].width / 2
}

/**
 * A keyboard for the library's search while a clip-on controller is attached, because Android draws
 * its own at the bottom of the screen, behind the controller, and an app can't move it.
 *
 * It is one focusable with a highlight of its own, rather than one per key: in touch mode a button
 * can't have the focus, and the first press on the D-pad would then start from the banner.
 */
@Composable
internal fun PadKeyboard(
    onCharacter: (Char) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showsSymbols by remember { mutableStateOf(false) }
    var highlight by remember { mutableStateOf(PadKeyboardLayout.START) }
    var isFocused by remember { mutableStateOf(false) }
    // The release that ends a press made somewhere else is not one of ours.
    var isPressed by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val page = if (showsSymbols) PadKeyboardLayout.SYMBOLS else PadKeyboardLayout.LETTERS
    val showsHighlight = isFocused && LocalInputModeManager.current.inputMode == InputMode.Keyboard

    fun press(key: PadKey) {
        when (key) {
            is PadKey.Character -> onCharacter(key.character)
            PadKey.Space -> onCharacter(' ')
            PadKey.Delete -> onDelete()
            PadKey.Done -> onDone()
            PadKey.OtherPage -> showsSymbols = !showsSymbols
        }
    }

    fun move(
        rows: Int,
        columns: Int,
    ): Boolean {
        val next = PadKeyboardLayout.move(page, highlight, rows, columns)
        if (next != null) highlight = next
        // Only up leads anywhere: to the games.
        return next != null || rows >= 0
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .focusRequester(focusRequester)
                .onKeyEvent { event ->
                    val isDown = event.type == KeyEventType.KeyDown
                    when (event.key.nativeKeyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> isDown && move(-1, 0)
                        KeyEvent.KEYCODE_DPAD_DOWN -> isDown && move(1, 0)
                        KeyEvent.KEYCODE_DPAD_LEFT -> isDown && move(0, -1)
                        KeyEvent.KEYCODE_DPAD_RIGHT -> isDown && move(0, 1)
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            // On the release, as for any button. If Done acted sooner, the release would
                            // reach the game that has the focus by then, and start it.
                            if (!isDown && isPressed) press(page[highlight.row][highlight.column])
                            isPressed = isDown
                            true
                        }
                        else -> false
                    }
                }
                .focusable()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        page.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val margin = PadKeyboardLayout.margin(row)
                if (margin > 0f) Spacer(Modifier.weight(margin))
                row.forEachIndexed { column, key ->
                    val position = KeyPosition(rowIndex, column)
                    Key(key, showsSymbols, isHighlighted = showsHighlight && highlight == position) {
                        highlight = position
                        press(key)
                    }
                }
                if (margin > 0f) Spacer(Modifier.weight(margin))
            }
        }
    }
}

@Composable
private fun RowScope.Key(
    key: PadKey,
    showsSymbols: Boolean,
    isHighlighted: Boolean,
    onClick: () -> Unit,
) {
    val colours = MaterialTheme.colorScheme
    val (background, foreground) =
        when {
            isHighlighted -> colours.primary to colours.onPrimary
            key == PadKey.Done -> colours.primaryContainer to colours.onPrimaryContainer
            else -> colours.surfaceContainerHighest to colours.onSurface
        }

    Box(
        modifier =
            Modifier
                .weight(key.width)
                .heightIn(min = KEY_HEIGHT)
                .clip(RoundedCornerShape(8.dp))
                .background(background)
                .focusProperties { canFocus = false }
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (key == PadKey.Delete) {
            Icon(
                imageVector = RetroForkIcons.Backspace,
                contentDescription = stringResource(R.string.pad_keyboard_delete),
                tint = foreground,
                modifier = Modifier.size(20.dp),
            )
        } else {
            val label =
                when (key) {
                    is PadKey.Character -> key.character.toString()
                    PadKey.Space -> stringResource(R.string.pad_keyboard_space)
                    PadKey.Done -> stringResource(R.string.pad_keyboard_done)
                    else -> if (showsSymbols) "ABC" else "123"
                }
            val typography = MaterialTheme.typography
            Text(
                text = label,
                color = foreground,
                style = if (key is PadKey.Character) typography.titleMedium else typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
