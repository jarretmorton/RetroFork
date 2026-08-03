package com.swordfish.lemuroid.app.mobile.feature.gamemenu.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.input.remap.GameRemapConfig
import com.swordfish.lemuroid.lib.input.remap.RemapStore
import com.swordfish.lemuroid.lib.input.remap.ViewportCalculator
import com.swordfish.lemuroid.lib.input.remap.ViewportConfig
import com.swordfish.lemuroid.lib.input.remap.ViewportPlacement
import com.swordfish.lemuroid.lib.input.remap.ViewportPreset

/**
 * Where the picture sits, per game and per orientation.
 *
 * The whole point on this project is clearing the bottom of a portrait screen for a Pocket Taco
 * clipped over it, so **Top ⅔** is the preset that matters and it is offered first.
 *
 * Deliberately shows the resulting numbers, not just the controls. A viewport that is subtly
 * wrong looks identical to one that is subtly right, and the phone is the only place it can be
 * judged — the same trap that made a working button remap look broken for three rounds. Seeing
 * "67% from top, +0px" next to the sliders is what makes a mis-set value obvious.
 */
@Composable
fun GameMenuViewportScreen(
    systemId: String,
    gameFileName: String,
    store: RemapStore,
    isLandscape: Boolean,
) {
    var config by remember {
        mutableStateOf(store.load(systemId, gameFileName) ?: GameRemapConfig())
    }

    // Top ⅔ rather than Full when nothing is set. Full was a lie the moment the clip-on inset
    // existed: with a pad attached the picture is already reduced, so a screen claiming "Full"
    // described something the user was not looking at.
    val placement =
        config.viewport
            ?.let { if (isLandscape) it.landscape else it.portrait }
            ?: ViewportPreset.TOP_TWO_THIRDS.toPlacement()

    fun persist(updated: ViewportPlacement?) {
        val viewport = config.viewport ?: ViewportConfig()
        val next =
            config.copy(
                viewport =
                    if (isLandscape) {
                        viewport.copy(landscape = updated)
                    } else {
                        viewport.copy(portrait = updated)
                    },
            )
        config = next
        store.save(systemId, gameFileName, next)
    }

    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            text =
                stringResource(
                    if (isLandscape) {
                        R.string.game_menu_viewport_landscape
                    } else {
                        R.string.game_menu_viewport_portrait
                    },
                ),
            style = MaterialTheme.typography.titleSmall,
        )

        Text(
            text = stringResource(R.string.game_menu_viewport_summary),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ViewportPreset.entries.forEach { preset ->
                val selected = ViewportPreset.matching(placement) == preset

                if (selected) {
                    Button(onClick = { persist(preset.toPlacement()) }) {
                        Text(presetLabel(preset))
                    }
                } else {
                    OutlinedButton(onClick = { persist(preset.toPlacement()) }) {
                        Text(presetLabel(preset))
                    }
                }
            }
        }

        Divider(modifier = Modifier.padding(vertical = 12.dp))

        // The exact values, so a mis-set viewport is readable rather than a matter of squinting.
        Text(
            text =
                stringResource(
                    R.string.game_menu_viewport_current,
                    placement.anchor,
                    placement.heightPct,
                    placement.offsetYPx,
                ),
            style = MaterialTheme.typography.labelMedium,
        )

        Text(
            text = stringResource(R.string.game_menu_viewport_height),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 12.dp),
        )
        Slider(
            value = placement.heightPct.toFloat(),
            onValueChange = { persist(placement.copy(heightPct = it.toInt())) },
            valueRange = ViewportCalculator.MIN_HEIGHT_PCT.toFloat()..ViewportCalculator.MAX_HEIGHT_PCT.toFloat(),
        )

        Text(
            text = stringResource(R.string.game_menu_viewport_offset),
            style = MaterialTheme.typography.bodySmall,
        )
        Slider(
            value = placement.offsetYPx.toFloat(),
            onValueChange = { persist(placement.copy(offsetYPx = it.toInt())) },
            valueRange = -OFFSET_RANGE_PX..OFFSET_RANGE_PX,
        )

        TextButton(onClick = { persist(null) }) {
            Text(stringResource(R.string.game_menu_viewport_reset))
        }
    }
}

@Composable
private fun presetLabel(preset: ViewportPreset): String =
    stringResource(
        when (preset) {
            ViewportPreset.FULL -> R.string.game_menu_viewport_full
            ViewportPreset.TOP_TWO_THIRDS -> R.string.game_menu_viewport_two_thirds
            ViewportPreset.TOP_HALF -> R.string.game_menu_viewport_half
        },
    )

/**
 * Enough to nudge the picture clear of a pad or a cutout, not enough to lose it. The calculator
 * clamps anyway, so this only keeps the slider usable.
 */
private const val OFFSET_RANGE_PX = 600f
