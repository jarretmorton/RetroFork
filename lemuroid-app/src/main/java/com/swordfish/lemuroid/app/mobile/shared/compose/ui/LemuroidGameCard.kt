package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.SaveMarks

private const val HIGHLIGHT_GROWTH = 0.12f
private val HIGHLIGHT_SHADOW = 14.dp

/** Ripples as usual, without the tint for having the focus: the size says that. */
@OptIn(ExperimentalMaterial3Api::class)
private val NO_FOCUS_TINT =
    RippleConfiguration(
        rippleAlpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0f, hoveredAlpha = 0.08f, pressedAlpha = 0.10f),
    )

/**
 * A game's cover and name.
 *
 * The one the controller is on grows, which is how it is told from the rest. It grows over what is
 * around it rather than pushing it aside, so whatever holds the card has to leave it room: 9dp at
 * the sides and 12dp above and below.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
fun LemuroidGameCard(
    modifier: Modifier = Modifier,
    game: Game,
    saveMarks: SaveMarks? = null,
    onClick: () -> Unit = { },
    onLongClick: () -> Unit = { },
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHighlighted by interactionSource.collectIsFocusedAsState()
    val highlight by animateFloatAsState(if (isHighlighted) 1f else 0f, tween(150), label = "highlight")
    val cardShape = CardDefaults.elevatedShape

    // The focus and the taps are the outer box's, which keeps its size. Scrolling to the focus while
    // that same box is growing stops short.
    Box(
        modifier =
            modifier
                .zIndex(highlight)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        ElevatedCard(
            modifier =
                Modifier.graphicsLayer {
                    scaleX = 1f + HIGHLIGHT_GROWTH * highlight
                    scaleY = scaleX
                    shadowElevation = HIGHLIGHT_SHADOW.toPx() * highlight
                    shape = cardShape
                },
            shape = cardShape,
        ) {
            CompositionLocalProvider(LocalRippleConfiguration provides NO_FOCUS_TINT) {
                Column(modifier = Modifier.fillMaxWidth().indication(interactionSource, LocalIndication.current)) {
                    Box {
                        LemuroidGameImage(game = game)
                        saveMarks?.let { SaveBadge(it, Modifier.align(Alignment.BottomEnd).padding(6.dp)) }
                    }
                    LemuroidGameTexts(game = game)
                }
            }
        }
    }
}
