package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ClipOnPadInset
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberClipOnPadInsetLive
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberClipOnPadInsetMax
import kotlin.math.roundToInt

/**
 * How much of the bottom of the screen a clipped-on controller covers — one value for the library,
 * the menus and the picture.
 *
 * Lives on the Input page because it describes the controller, not the game: the same pad covers
 * the same strip of glass whatever is running. It is also the only place it can be judged
 * honestly, since the library is visible behind the slider and moves as it is dragged.
 *
 * **Hand-rolled rather than `LemuroidSettingsSlider`.** The shared component wraps a Material
 * slider in a list row that takes no focus, so a D-pad could never reach it — and the point of
 * this setting is a controller that makes touching the bottom of the screen awkward. The row owns
 * the focus and handles left/right itself, so it works the same by thumb or by pad.
 *
 * Drags the *live* inset, which is why it is worth dragging with nothing clipped on: the screen
 * behind it moves as it moves. Where it is let go is remembered, and is what the pad will be worth
 * the next time one appears — but a pad appearing or leaving, or the app starting without one,
 * overrules whatever was left here.
 */
@Composable
fun ClipOnInsetSetting() {
    var value by rememberClipOnPadInsetLive()
    val maxDp = rememberClipOnPadInsetMax()
    var focused by remember { mutableStateOf(false) }

    fun nudge(deltaDp: Int) {
        value = ClipOnPadInset.snap(value + deltaDp, maxDp)
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            nudge(-ClipOnPadInset.STEP_DP)
                            true
                        }

                        Key.DirectionRight -> {
                            nudge(ClipOnPadInset.STEP_DP)
                            true
                        }

                        else -> false
                    }
                }
                .focusable()
                .background(
                    // Without this the D-pad moves an invisible cursor. The mobile UI was built
                    // for touch and has no focus visuals of its own.
                    if (focused) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title_clip_on_inset),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.settings_description_clip_on_inset, value),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
        )
        Slider(
            // The row already holds focus; a second focusable inside it would give the D-pad two
            // places to land on one control.
            modifier = Modifier.focusProperties { canFocus = false },
            value = value.toFloat(),
            // Snap rather than truncate: `toInt()` on a stop of 247.99998 gives 247, and the float
            // error differs by drag direction, so the same thumb position produced two values.
            onValueChange = { value = ClipOnPadInset.snap(it.roundToInt(), maxDp) },
            valueRange = 0f..maxDp.toFloat(),
            steps = ClipOnPadInset.sliderSteps(maxDp),
        )
    }
}
