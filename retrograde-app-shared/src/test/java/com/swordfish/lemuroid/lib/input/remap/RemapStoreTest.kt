package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RemapStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var root: File
    private lateinit var store: RemapStore

    private val config =
        GameRemapConfig(
            devices = mapOf("taco" to DeviceRemap(mapOf("KEYCODE_BUTTON_A" to "RETRO_B"))),
        )

    @Before
    fun setUp() {
        root = temporaryFolder.newFolder("configs")
        store = RemapStore(root)
    }

    @Test
    fun `a config lands under its system directory`() {
        store.save("snes", "Super Mario World.smc", config)

        val expected = File(File(root, "snes"), "Super Mario World.smc.remap.json")
        assertTrue(expected.isFile)
    }

    @Test
    fun `save then load round-trips`() {
        store.save("snes", "Super Mario World.smc", config)

        assertEquals(config, store.load("snes", "Super Mario World.smc"))
    }

    @Test
    fun `a missing config is null, not an error`() {
        assertNull(store.load("snes", "Never Played.smc"))
    }

    @Test
    fun `the same rom name under two systems does not collide`() {
        val other = GameRemapConfig(devices = mapOf("taco" to DeviceRemap(mapOf("KEYCODE_BUTTON_A" to "RETRO_X"))))

        store.save("snes", "Tetris.rom", config)
        store.save("gb", "Tetris.rom", other)

        assertEquals(config, store.load("snes", "Tetris.rom"))
        assertEquals(other, store.load("gb", "Tetris.rom"))
    }

    @Test
    fun `saving twice overwrites rather than failing`() {
        val updated = GameRemapConfig(dpadDrivesLeftStick = true)

        assertTrue(store.save("n64", "Mario Kart 64.n64", config))
        assertTrue(store.save("n64", "Mario Kart 64.n64", updated))

        assertEquals(updated, store.load("n64", "Mario Kart 64.n64"))
    }

    @Test
    fun `no temp file is left behind`() {
        store.save("snes", "Super Mario World.smc", config)

        val leftovers = File(root, "snes").listFiles()!!.filter { it.name.endsWith(".tmp") }
        assertTrue(leftovers.isEmpty())
    }

    @Test
    fun `a corrupt config reads as null instead of throwing`() {
        store.save("snes", "Super Mario World.smc", config)
        store.configFile("snes", "Super Mario World.smc").writeText("{ truncated")

        // A game must still launch.
        assertNull(store.load("snes", "Super Mario World.smc"))
    }

    @Test
    fun `delete removes the config, which is how reset to defaults works`() {
        store.save("snes", "Super Mario World.smc", config)

        assertTrue(store.delete("snes", "Super Mario World.smc"))
        assertNull(store.load("snes", "Super Mario World.smc"))
    }

    @Test
    fun `deleting a config that was never there is not a failure to report`() {
        assertFalse(store.delete("snes", "Never Played.smc"))
    }

    @Test
    fun `copy duplicates another game's config`() {
        store.save("snes", "Super Mario World.smc", config)

        assertTrue(store.copy("snes", "Super Mario World.smc", "snes", "Super Metroid.smc"))
        assertEquals(config, store.load("snes", "Super Metroid.smc"))
    }

    @Test
    fun `copy across systems works`() {
        store.save("snes", "Super Mario World.smc", config)

        assertTrue(store.copy("snes", "Super Mario World.smc", "gb", "Tetris.gb"))
        assertEquals(config, store.load("gb", "Tetris.gb"))
    }

    @Test
    fun `copying from a game with no config fails without creating anything`() {
        assertFalse(store.copy("snes", "Nothing Here.smc", "gb", "Tetris.gb"))
        assertNull(store.load("gb", "Tetris.gb"))
    }

    @Test
    fun `a config written by hand into the tree is picked up`() {
        // The Gate 7 path: no app involvement, just a text editor.
        val dir = File(root, "snes").apply { mkdirs() }
        File(dir, "Super Mario World.smc.remap.json").writeText(
            """
            { "version": 1, "devices": { "taco": { "bindings": { "KEYCODE_BUTTON_A": "RETRO_B" } } } }
            """.trimIndent(),
        )

        val loaded = store.load("snes", "Super Mario World.smc")

        assertEquals("RETRO_B", loaded?.devices?.get("taco")?.bindings?.get("KEYCODE_BUTTON_A"))
    }

    @Test
    fun `listConfigured finds every config in the tree, sorted`() {
        store.save("snes", "Super Mario World.smc", config)
        store.save("n64", "Mario Kart 64.n64", config)
        store.save("snes", "Super Metroid.smc", config)

        assertEquals(
            listOf(
                RemapStore.ConfiguredGame("n64", "Mario Kart 64.n64"),
                RemapStore.ConfiguredGame("snes", "Super Mario World.smc"),
                RemapStore.ConfiguredGame("snes", "Super Metroid.smc"),
            ),
            store.listConfigured(),
        )
    }

    @Test
    fun `listConfigured is empty when nothing is configured`() {
        assertTrue(store.listConfigured().isEmpty())
    }

    @Test
    fun `listConfigured ignores unrelated files in the tree`() {
        store.save("snes", "Super Mario World.smc", config)
        File(root, "snes").resolve("notes.txt").writeText("hello")
        File(root, "loose.remap.json").writeText("{}")

        assertEquals(listOf(RemapStore.ConfiguredGame("snes", "Super Mario World.smc")), store.listConfigured())
    }
}
