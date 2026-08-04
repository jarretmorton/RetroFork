package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * After a scroll settles, pull the top row flush with the top of the list.
 *
 * A clip-on pad takes a fixed strip off the bottom of the screen, which leaves the library showing
 * a couple of whole rows and a sliver of the next. A sliver is worse than nothing: it reads as
 * content you can see rather than content you have to reach.
 *
 * **Implemented as a settle rather than a `SnapFlingBehavior`.** The fling-behaviour APIs for grids
 * moved between Compose Foundation versions and this project cannot compile locally, so a wrong
 * guess costs a thirteen-minute CI round trip. `animateScrollToItem` and `layoutInfo` have been
 * stable throughout.
 */
@Composable
fun SnapRowsToTop(state: LazyListState) {
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val rowHeight = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return@collect
                val move =
                    settleDirection(
                        offset = state.firstVisibleItemScrollOffset,
                        rowHeight = rowHeight,
                        canScrollForward = state.canScrollForward,
                    ) ?: return@collect

                val target =
                    if (move == Settle.FORWARD) {
                        state.layoutInfo.visibleItemsInfo.firstOrNull { it.offset >= 0 }?.index
                    } else {
                        state.firstVisibleItemIndex
                    }

                target?.let { state.animateScrollToItem(it) }
            }
    }
}

/** As [SnapRowsToTop], for a grid. */
@Composable
fun SnapRowsToTop(state: LazyGridState) {
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val rowHeight =
                    state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: return@collect
                val move =
                    settleDirection(
                        offset = state.firstVisibleItemScrollOffset,
                        rowHeight = rowHeight,
                        canScrollForward = state.canScrollForward,
                    ) ?: return@collect

                val target =
                    if (move == Settle.FORWARD) {
                        // The first cell whose top edge has cleared the viewport — i.e. the start
                        // of the next row. Asking for `firstVisibleItemIndex + 1` would advance one
                        // *cell*, which in a three-column grid is a third of a row sideways.
                        state.layoutInfo.visibleItemsInfo.firstOrNull { it.offset.y >= 0 }?.index
                    } else {
                        state.firstVisibleItemIndex
                    }

                target?.let { state.animateScrollToItem(it) }
            }
    }
}

private enum class Settle { FORWARD, BACK }

/**
 * Which way to settle, or null to leave the list exactly where the user put it.
 *
 * Two of the guards exist because of bugs this caused:
 *
 * - **The slack band.** Animating the scroll flips `isScrollInProgress`, which fires this again,
 *   which nudges again — the visible "moves, then moves a little" judder. Treating anything within
 *   a hair of a boundary as already settled ends that, and stops the list arguing with someone who
 *   deliberately stopped near a row edge.
 * - **The end of the list.** A short grid — two rows of systems, say — cannot scroll a full row, so
 *   the nearest boundary is always the top and the list bounced straight back every time, making
 *   the second row impossible to rest on. At the end, do nothing at all.
 */
private fun settleDirection(
    offset: Int,
    rowHeight: Int,
    canScrollForward: Boolean,
): Settle? {
    if (rowHeight <= 0) return null
    if (!canScrollForward) return null

    val slack = rowHeight * SLACK_FRACTION
    if (offset <= slack || offset >= rowHeight - slack) return null

    return if (offset * 2 >= rowHeight) Settle.FORWARD else Settle.BACK
}

/** Wide enough to absorb the settle's own scroll, narrow enough that a real sliver still snaps. */
private const val SLACK_FRACTION = 0.10f
