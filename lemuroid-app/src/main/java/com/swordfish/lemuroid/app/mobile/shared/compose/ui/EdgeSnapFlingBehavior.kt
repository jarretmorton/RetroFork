package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.abs

/**
 * Snaps to whichever edge you are travelling towards: a row's bottom to the bottom of the screen
 * going down, a row's top to the top going up.
 *
 * Foundation's own `rememberSnapFlingBehavior` always snaps to the same edge whichever way you
 * came, which is what made scrolling down feel wrong — the row you were chasing stopped half off
 * the bottom. Hand-rolled rather than configured through `SnapLayoutInfoProvider` because that
 * API's shape differs between the Compose version pinned here and the one upstream documents, and
 * an unverifiable signature is a build wasted; `FlingBehavior` itself has been stable for years.
 *
 * One motion, not two. The target is worked out before anything moves and animated to directly,
 * rather than letting the fling run and then settling — that settle is what read as "moves, then
 * moves a little" the first time row snapping was tried.
 */
@Composable
fun rememberEdgeSnapFlingBehavior(listState: LazyListState): FlingBehavior =
    remember(listState) { EdgeSnapFlingBehavior(listState) }

/** Below this many pixels a row counts as already aligned, so a flick moves on to the next one. */
private const val ALIGNED_WITHIN_PX = 2f

private class EdgeSnapFlingBehavior(private val listState: LazyListState) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val target = snapTarget(initialVelocity) ?: return initialVelocity

        var consumed = 0f
        animate(
            initialValue = 0f,
            targetValue = target,
            initialVelocity = initialVelocity,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
        ) { value, _ ->
            consumed += scrollBy(value - consumed)
        }

        return 0f
    }

    /**
     * How far to scroll, in pixels, positive being forward. Null when there is nothing to snap to
     * and the fling should be left alone.
     */
    private fun snapTarget(velocity: Float): Float? {
        val info = listState.layoutInfo
        val items = info.visibleItemsInfo
        if (items.isEmpty()) return null

        // Positive velocity is forward, towards later rows — confirmed against Foundation's own
        // snapping, which gives its scroll offset the sign of the velocity.
        val forward = velocity > 0f

        val distances =
            items.map { item ->
                if (forward) {
                    (item.offset + item.size - info.viewportEndOffset).toFloat()
                } else {
                    (item.offset - info.viewportStartOffset).toFloat()
                }
            }

        val ahead =
            if (forward) {
                distances.filter { it > ALIGNED_WITHIN_PX }.minOrNull()
            } else {
                distances.filter { it < -ALIGNED_WITHIN_PX }.maxOrNull()
            }

        // Nothing further on in the direction of travel — the end of the list — so settle on
        // whichever edge is nearest rather than refusing to snap at all.
        return ahead ?: distances.minByOrNull { abs(it) }
    }
}
