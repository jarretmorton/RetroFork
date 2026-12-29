package com.swordfish.lemuroid.lib.saves

import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SaveMarksReaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val reader = SaveMarksReader({ File(folder.root, "saves/$it") }, { File(folder.root, "states/$it") })

    @Test
    fun `finds an in-game save and counts the slots`() {
        write("saves/n64/Star Racer.srm", 0, 0, 7)
        write("states/n64/Star Racer.z64.slot1", 1)
        write("states/n64/Star Racer.z64.slot1.metadata", 1)
        write("states/n64/Star Racer.z64.slot4", 1)

        assertEquals(mapOf(1 to SaveMarks(true, 2)), read(game(1, "n64", "Star Racer.z64")))
    }

    @Test
    fun `leaves out a game with only an automatic state`() {
        write("states/n64/Star Racer.z64.state", 1)

        assertEquals(emptyMap<Int, SaveMarks>(), read(game(1, "n64", "Star Racer.z64")))
    }

    @Test
    fun `does not count a save that is empty or one byte repeated`() {
        write("saves/gba/Blank.srm", -1, -1, -1)
        write("saves/gba/Empty.srm")

        assertEquals(emptyMap<Int, SaveMarks>(), read(game(1, "gba", "Blank.gba"), game(2, "gba", "Empty.gba")))
    }

    @Test
    fun `keeps systems and similar names apart`() {
        write("saves/gb/Quest.srm", 1, 2)
        write("states/gb/Quest 2.gb.slot1", 1)

        assertEquals(
            mapOf(1 to SaveMarks(true, 0), 3 to SaveMarks(false, 1)),
            read(game(1, "gb", "Quest.gb"), game(2, "gbc", "Quest.gbc"), game(3, "gb", "Quest 2.gb")),
        )
    }

    private fun read(vararg games: Game) = runBlocking { reader.read(games.toList()) }

    private fun write(
        path: String,
        vararg bytes: Int,
    ) {
        val file = File(folder.root, path)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(bytes.size) { bytes[it].toByte() })
    }

    private fun game(
        id: Int,
        systemId: String,
        fileName: String,
    ) = Game(
        id = id,
        fileName = fileName,
        fileUri = "",
        title = fileName,
        systemId = systemId,
        developer = null,
        coverFrontUrl = null,
        lastIndexedAt = 0,
    )
}
