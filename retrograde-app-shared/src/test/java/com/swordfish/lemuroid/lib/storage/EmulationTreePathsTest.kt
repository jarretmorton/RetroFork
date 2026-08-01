package com.swordfish.lemuroid.lib.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * The layout is the contract the human relies on when browsing `Emulation/` in the Files app,
 * and the one Phase 2 mirrors onto OneDrive. If these paths drift, saves silently go missing.
 */
class EmulationTreePathsTest {
    private val root = File("/storage/emulated/0/Emulation")

    @Test
    fun `saves are grouped per system`() {
        assertEquals(
            File("/storage/emulated/0/Emulation/saves/gba"),
            EmulationTreePaths.saves(root, "gba"),
        )
    }

    @Test
    fun `states are grouped per system`() {
        assertEquals(
            File("/storage/emulated/0/Emulation/states/snes"),
            EmulationTreePaths.states(root, "snes"),
        )
    }

    @Test
    fun `configs are grouped per system`() {
        assertEquals(
            File("/storage/emulated/0/Emulation/configs/n64"),
            EmulationTreePaths.configs(root, "n64"),
        )
    }

    @Test
    fun `logs sit at the top of the tree`() {
        assertEquals(File("/storage/emulated/0/Emulation/logs"), EmulationTreePaths.logs(root))
    }

    @Test
    fun `parent directories have no system segment`() {
        assertEquals(File("/storage/emulated/0/Emulation/saves"), EmulationTreePaths.saves(root))
        assertEquals(File("/storage/emulated/0/Emulation/states"), EmulationTreePaths.states(root))
    }

    @Test
    fun `a system id cannot climb out of the tree`() {
        val escaped = EmulationTreePaths.saves(root, "../../../etc")
        assertFalse(
            "Path traversal in a system id must not escape the tree: $escaped",
            escaped.canonicalPath.startsWith("/etc"),
        )
        assertEquals(File("/storage/emulated/0/Emulation/saves/.._.._.._etc"), escaped)
    }

    @Test
    fun `separators in a system id are neutralised`() {
        assertEquals("a_b", EmulationTreePaths.sanitizeSystemId("a/b"))
    }

    @Test
    fun `an empty system id falls back rather than writing to the parent`() {
        assertEquals("unknown", EmulationTreePaths.sanitizeSystemId(""))
        assertEquals(
            File("/storage/emulated/0/Emulation/saves/unknown"),
            EmulationTreePaths.saves(root, ""),
        )
    }
}

/**
 * The migration maps old state files back to their game via these names. Getting it wrong sends
 * a state to `_unsorted/` — recoverable, but it looks like data loss to the user.
 */
class StateFileNamingTest {
    @Test
    fun `auto save maps to the game key`() {
        assertEquals("Zelda", StateFileNaming.gameKeyFromStateFile("Zelda.gba.state"))
    }

    @Test
    fun `slot saves map to the game key`() {
        assertEquals("Zelda", StateFileNaming.gameKeyFromStateFile("Zelda.gba.slot1"))
        assertEquals("Zelda", StateFileNaming.gameKeyFromStateFile("Zelda.gba.slot4"))
    }

    @Test
    fun `slot metadata maps to the game key`() {
        assertEquals("Zelda", StateFileNaming.gameKeyFromStateFile("Zelda.gba.slot1.metadata"))
    }

    @Test
    fun `a title containing dots keeps everything but the rom extension`() {
        assertEquals(
            "Sonic 3 - Knuckles v1.2",
            StateFileNaming.gameKeyFromStateFile("Sonic 3 - Knuckles v1.2.md.slot2"),
        )
    }
}
