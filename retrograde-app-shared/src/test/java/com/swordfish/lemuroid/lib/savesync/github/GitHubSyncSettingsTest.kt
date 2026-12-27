package com.swordfish.lemuroid.lib.savesync.github

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class GitHubSyncSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val timeZone = TimeZone.getDefault()

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))

    @After
    fun tearDown() = TimeZone.setDefault(timeZone)

    @Test
    fun `reads a repository as it is written, or out of its address`() {
        listOf(
            "Owner/saves",
            " Owner/saves ",
            "https://github.com/Owner/saves",
            "github.com/Owner/saves.git/",
            "Owner/saves/",
        )
            .forEach { assertEquals(it, "Owner/saves", GitHubSyncSettings.parseRepository(it)) }
    }

    @Test
    fun `refuses what is not a repository`() {
        listOf("", "saves", "Owner/", "Owner/saves/tree/main", "Own er/saves", "https://example.com/Owner/saves")
            .forEach { assertNull(it, GitHubSyncSettings.parseRepository(it)) }
    }

    @Test
    fun `an empty branch is main`() {
        val details = GitHubSyncSettings.Details(repository = "Owner/saves")

        assertEquals("main", GitHubSyncSettings.connection(details, "token")?.branch)
    }

    /** In the evening it is already tomorrow in UTC, which must not cost a day. */
    @Test
    fun `counts days from the date on this device`() {
        val evening = time("2026-12-28T04:00:00")

        assertEquals(0, GitHubSyncSettings.daysUntil(time("2026-12-27T00:00:00"), evening))
        assertEquals(7, GitHubSyncSettings.daysUntil(time("2027-01-03T00:00:00"), evening))
        assertEquals(-1, GitHubSyncSettings.daysUntil(time("2026-12-26T00:00:00"), evening))
    }

    @Test
    fun `sets aside only that game's automatic state`() {
        listOf("Zelda.gba.state", "Zelda.gba.state.metadata", "Zelda.gba.slot1", "Zelda 2.gba.state")
            .forEach { folder.newFile(it) }

        AutomaticStates.setAside(folder.root, "Zelda")

        assertEquals(
            setOf("Zelda.gba.state.aside", "Zelda.gba.state.metadata.aside", "Zelda.gba.slot1", "Zelda 2.gba.state"),
            folder.root.list().orEmpty().toSet(),
        )
    }

    private fun time(utc: String): Long =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(utc)!!
            .time
}
