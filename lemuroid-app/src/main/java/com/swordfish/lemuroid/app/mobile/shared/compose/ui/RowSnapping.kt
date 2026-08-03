package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filter

/**
 * After a scroll settles, pull the top row flush with the top of the list.
 *
 * A clip-on pad takes a fixed strip off the bottom of the screen, which leaves the library
 * showing a couple of whole rows and a sliver of the next. A sliver is worse than nothing: it
 * reads as content you can see rather than content you have to reach, and every glance costs a
 * re-check of whether there is more.
 *
 * **Implemented as a settle rather than a `SnapFlingBehavior`.** The fling-behaviour APIs for
 * grids moved between Compose Foundation versions, and this project cannot compile locally — a
 * wrong guess costs a thirteen-minute CI round trip to discover. `animateScrollToItem` and
 * `firstVisibleItem*` have been stable throughout, so this works whatever the BOM resolves to.
 * The visible difference is that the alignment happens once the fling stops rather than being
 * part of it.
 */
@Composable
fun SnapRowsToTop(state: LazyListState) {
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .filter { !it }
            .collect {
                val offset = state.firstVisibleItemScrollOffset
                if (offset == 0) return@collect

                val height = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return@collect
                state.animateScrollToItem(state.firstVisibleItemIndex + nextRow(offset, height))
            }
    }
}

/**
 * As [SnapRowsToTop], for a grid.
 *
 * `firstVisibleItemIndex` can be any cell in the partly-scrolled row, but every cell in a row
 * shares its top edge, so scrolling to that cell aligns the whole row.
 */
@Composable
fun SnapRowsToTop(state: LazyGridState) {
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .filter { !it }
            .collect {
                val offset = state.firstVisibleItemScrollOffset
                if (offset == 0) return@collect

                val height = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: return@collect
                state.animateScrollToItem(state.firstVisibleItemIndex + nextRow(offset, height))
            }
    }
}

/**
 * Whether to finish hiding the top row or bring it back, whichever is nearer.
 *
 * Rounding to the closer edge rather than always advancing means a small drag springs back
 * instead of stealing a row the user was still looking at.
 */
private fun nextRow(
    offset: Int,
    rowHeight: Int,
): Int = if (rowHeight > 0 && offset * 2 >= rowHeight) 1 else 0
