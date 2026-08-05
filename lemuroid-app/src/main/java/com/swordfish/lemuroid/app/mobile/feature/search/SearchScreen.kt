package com.swordfish.lemuroid.app.mobile.feature.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ForkMark
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.IconScreen
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidEmptyView
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameListRow
import com.swordfish.lemuroid.lib.library.db.entity.Game

@Composable
fun SearchScreen(
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel,
    searchQuery: String,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
    onResetSearchQuery: () -> Unit,
) {
    val searchState = viewModel.searchState.collectAsState(SearchViewModel.UIState.Idle)
    val searchGames = viewModel.searchResults.collectAsLazyPagingItems()

    LaunchedEffect(Unit) {
        onResetSearchQuery()
    }

    LaunchedEffect(key1 = searchQuery) {
        viewModel.queryString.value = searchQuery
    }

    // The same screen the library is, so searching does not feel like leaving the app's amber for
    // somewhere else. The result rows are transparent for the same reason — see LemuroidGameListRow.
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(IconScreen.brush()),
    ) {
        // Outside the AnimatedContent on purpose: the mark belongs to the screen, not to any one
        // of its states, so it stays put while suggestions give way to a spinner and then to
        // results rather than fading out and back with each of them. Same weight and same place as
        // the one behind the library.
        ForkMark(modifier = Modifier.align(Alignment.Center))

        AnimatedContent(
            targetState = searchState.value,
            label = "SearchContent",
            transitionSpec = { fadeIn() togetherWith fadeOut() },
        ) { state ->
            when {
                state == SearchViewModel.UIState.Idle -> {
                    SearchEmptyView(stringResource(R.string.game_page_search_suggestion))
                }

                state == SearchViewModel.UIState.Loading -> {
                    SearchLoadingView()
                }

                state == SearchViewModel.UIState.Ready && searchGames.itemCount == 0 -> {
                    SearchEmptyView(stringResource(id = R.string.empty_view_default))
                }

                else -> {
                    SearchResultsView(
                        searchGames,
                        onGameClick,
                        onGameLongClick,
                        onGameFavoriteToggle,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResultsView(
    games: LazyPagingItems<Game>,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(games.itemCount, key = { games[it]?.id ?: it }) { index ->
            val game = games[index] ?: return@items

            LemuroidGameListRow(
                modifier = Modifier.animateItem(),
                game = game,
                onClick = { onGameClick(game) },
                onLongClick = { onGameLongClick(game) },
                onFavoriteToggle = { isFavorite ->
                    onGameFavoriteToggle(game, isFavorite)
                },
            )
        }
    }
}

@Composable
private fun SearchEmptyView(text: String) {
    LemuroidEmptyView(text = text)
}

@Composable
private fun SearchLoadingView() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}
