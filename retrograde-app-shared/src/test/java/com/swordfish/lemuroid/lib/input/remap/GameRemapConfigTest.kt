package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRemapConfigTest {
    @Test
    fun `a config round-trips`() {
        val config =
            GameRemapConfig(
                viewport =
                    ViewportConfig(
                        portrait = ViewportPlacement(ViewportPlacement.ANCHOR_TOP, 62, 0),
                        landscape = null,
                    ),
                dpadDrivesLeftStick = true,
                devices =
                    mapOf(
                        "abc" to
                            DeviceRemap(
                                bindings = mapOf("KEYCODE_BUTTON_L1" to "RETRO_L2"),
                                analogMagnitude = 0.8f,
                            ),
                    ),
            )

        assertEquals(config, GameRemapConfig.fromJsonOrNull(GameRemapConfig.toJson(config)))
    }

    @Test
    fun `a minimal hand-written config parses`() {
        // The Gate 7 shape: someone opens a text editor and swaps two buttons.
        val json =
            """
            {
              "version": 1,
              "devices": {
                "abc": { "bindings": { "KEYCODE_BUTTON_A": "RETRO_B", "KEYCODE_BUTTON_B": "RETRO_A" } }
              }
            }
            """.trimIndent()

        val config = GameRemapConfig.fromJsonOrNull(json)

        assertNotNull(config)
        assertEquals("RETRO_B", config!!.devices["abc"]?.bindings?.get("KEYCODE_BUTTON_A"))
        assertEquals(1.0f, config.devices["abc"]!!.analogMagnitude, 0.0001f)
        assertNull(config.viewport)
        assertNull(config.dpadDrivesLeftStick)
    }

    @Test
    fun `an empty object is a valid do-nothing config`() {
        val config = GameRemapConfig.fromJsonOrNull("{}")

        assertNotNull(config)
        assertEquals(GameRemapConfig.VERSION, config!!.version)
        assertTrue(config.devices.isEmpty())
    }

    @Test
    fun `unknown fields at the current version are ignored, not fatal`() {
        val json =
            """
            {
              "version": 1,
              "somethingUnrecognised": { "nested": true },
              "devices": { "abc": { "bindings": {}, "unknownDeviceField": 3 } }
            }
            """.trimIndent()

        val config = GameRemapConfig.fromJsonOrNull(json)

        assertNotNull(config)
        assertEquals(1, config!!.version)
    }

    /**
     * Replaces an earlier test that asserted the opposite, and the reversal is the point of
     * PLAN.md 5.2.
     *
     * Tolerating a newer version looked generous — "do not strand a config from a future build" —
     * but `ignoreUnknownKeys` means the newer file parses with its newer keys *dropped*. What
     * loads is not what the file says, and nothing on screen distinguishes the two. A file that
     * unbinds a button in a way this build cannot express would come back bound.
     */
    @Test
    fun `a newer version is refused outright, since ignoring its keys would misread it`() {
        // Derived, not a literal: a hardcoded version here passes until the schema reaches it.
        val json =
            """
            {
              "version": ${GameRemapConfig.VERSION + 1},
              "somethingFromTheFuture": { "nested": true },
              "devices": { "abc": { "bindings": {} } }
            }
            """.trimIndent()

        assertNull(GameRemapConfig.fromJsonOrNull(json))
    }

    @Test
    fun `malformed json yields null rather than throwing`() {
        // A game must still launch when someone leaves a trailing comma in a text editor.
        assertNull(GameRemapConfig.fromJsonOrNull("{ this is not json"))
        assertNull(GameRemapConfig.fromJsonOrNull(""))
    }

    @Test
    fun `the file name keeps the rom extension`() {
        // Super Mario World.smc and .sfc are different games in the tree; dropping the extension
        // would collide them.
        assertEquals(
            "Super Mario World.smc.remap.json",
            GameRemapConfig.fileNameFor("Super Mario World.smc"),
        )
    }

    @Test
    fun `every target name parses back to itself`() {
        RemapTarget.entries.forEach {
            assertEquals(it, RemapTarget.parse(it.name))
        }
    }

    @Test
    fun `target parsing tolerates surrounding whitespace and rejects nonsense`() {
        assertEquals(RemapTarget.RETRO_A, RemapTarget.parse("  RETRO_A "))
        assertNull(RemapTarget.parse("retro_a"))
        assertNull(RemapTarget.parse(""))
    }

    @Test
    fun `target families are classified correctly`() {
        assertTrue(RemapTarget.ANALOG_RIGHT_LEFT.isAnalog)
        assertTrue(RemapTarget.ACTION_QUICK_SAVE.isAction)
        assertTrue(!RemapTarget.RETRO_A.isAnalog && !RemapTarget.RETRO_A.isAction)
        assertTrue(!RemapTarget.UNBOUND.isAnalog && !RemapTarget.UNBOUND.isAction)
    }
}
