package com.swordfish.lemuroid.app.mobile.feature.home

import com.swordfish.lemuroid.lib.library.db.entity.Game
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySearchTest {
    @Test
    fun `finds part of a word in any case`() = assertFinds("RAC", "Star Racer")

    @Test
    fun `finds every word in any order`() = assertFinds(" racer  star ", "Star Racer")

    @Test
    fun `looks past accents both ways`() {
        assertFinds("pokemon", "Pokémon Quest")
        assertFinds("Pokémon", "Pokémon Quest")
    }

    @Test
    fun `finds nothing for a word that is in no title`() = assertFinds("star golf")

    private fun assertFinds(
        query: String,
        vararg titles: String,
    ) = assertEquals(titles.toList(), searchGames(GAMES, query).map { it.title })

    private companion object {
        val GAMES =
            listOf("Star Racer", "Pokémon Quest", "Mini Golf").mapIndexed { index, title ->
                Game(
                    id = index,
                    fileName = title,
                    fileUri = "",
                    title = title,
                    systemId = "n64",
                    developer = null,
                    coverFrontUrl = null,
                    lastIndexedAt = 0,
                )
            }
    }
}
