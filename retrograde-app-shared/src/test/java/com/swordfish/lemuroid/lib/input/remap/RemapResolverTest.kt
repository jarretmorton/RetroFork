package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemapResolverTest {
    private companion object {
        const val TACO = "6d1abd6f295aa0f51168ff5c50da54a50563eaca"
        const val OTHER_PAD = "0000000000000000000000000000000000000000"

        const val BUTTON_A = 96
        const val BUTTON_B = 97
        const val BUTTON_L1 = 102
        const val BUTTON_MODE = 110

        /** Stands in for KeyEvent.keyCodeFromString, which is Android-only. */
        val KEY_CODES =
            mapOf(
                "KEYCODE_BUTTON_A" to BUTTON_A,
                "KEYCODE_BUTTON_B" to BUTTON_B,
                "KEYCODE_BUTTON_L1" to BUTTON_L1,
                "KEYCODE_BUTTON_MODE" to BUTTON_MODE,
            )

        val DEFAULTS =
            mapOf(
                BUTTON_A to RemapTarget.RETRO_A,
                BUTTON_B to RemapTarget.RETRO_B,
                BUTTON_L1 to RemapTarget.RETRO_L,
            )
    }

    private fun resolve(
        config: GameRemapConfig?,
        descriptor: String = TACO,
    ) = RemapResolver.resolve(DEFAULTS, config, descriptor) { KEY_CODES[it] }

    private fun configOf(
        bindings: Map<String, String>,
        descriptor: String = TACO,
        analogMagnitude: Float = 1.0f,
        dpadDrivesLeftStick: Boolean? = null,
    ) = GameRemapConfig(
        dpadDrivesLeftStick = dpadDrivesLeftStick,
        devices = mapOf(descriptor to DeviceRemap(bindings, analogMagnitude)),
    )

    @Test
    fun `no config leaves the defaults untouched`() {
        val resolved = resolve(null)

        assertEquals(DEFAULTS, resolved.bindings)
        assertNull(resolved.dpadDrivesLeftStick)
        assertTrue(resolved.problems.isEmpty())
    }

    @Test
    fun `an override replaces one binding and keeps the rest`() {
        val resolved = resolve(configOf(mapOf("KEYCODE_BUTTON_A" to "RETRO_B")))

        assertEquals(RemapTarget.RETRO_B, resolved.bindings[BUTTON_A])
        assertEquals(RemapTarget.RETRO_B, resolved.bindings[BUTTON_B])
        assertEquals(RemapTarget.RETRO_L, resolved.bindings[BUTTON_L1])
        assertTrue(resolved.problems.isEmpty())
    }

    @Test
    fun `swapping two buttons works, which is the Gate 7 hand-edit`() {
        val resolved =
            resolve(
                configOf(
                    mapOf(
                        "KEYCODE_BUTTON_A" to "RETRO_B",
                        "KEYCODE_BUTTON_B" to "RETRO_A",
                    ),
                ),
            )

        assertEquals(RemapTarget.RETRO_B, resolved.bindings[BUTTON_A])
        assertEquals(RemapTarget.RETRO_A, resolved.bindings[BUTTON_B])
    }

    @Test
    fun `a binding can add a key the defaults never had`() {
        val resolved = resolve(configOf(mapOf("KEYCODE_BUTTON_MODE" to "ACTION_OPEN_MENU")))

        assertEquals(RemapTarget.ACTION_OPEN_MENU, resolved.bindings[BUTTON_MODE])
        assertEquals(DEFAULTS.size + 1, resolved.bindings.size)
    }

    @Test
    fun `UNBOUND is preserved rather than falling back to the default`() {
        val resolved = resolve(configOf(mapOf("KEYCODE_BUTTON_A" to "UNBOUND")))

        // Absence would inherit RETRO_A; UNBOUND is how a config says "do nothing".
        assertEquals(RemapTarget.UNBOUND, resolved.bindings[BUTTON_A])
    }

    @Test
    fun `an unknown key is skipped and reported, and the rest still apply`() {
        val resolved =
            resolve(
                configOf(
                    mapOf(
                        "KEYCODE_BUTTON_NONSENSE" to "RETRO_A",
                        "KEYCODE_BUTTON_A" to "RETRO_X",
                    ),
                ),
            )

        assertEquals(RemapTarget.RETRO_X, resolved.bindings[BUTTON_A])
        assertEquals(1, resolved.problems.size)
        assertTrue(resolved.problems.single().contains("KEYCODE_BUTTON_NONSENSE"))
    }

    @Test
    fun `an unknown target is skipped and reported`() {
        val resolved = resolve(configOf(mapOf("KEYCODE_BUTTON_A" to "RETRO_TURBO")))

        assertEquals(RemapTarget.RETRO_A, resolved.bindings[BUTTON_A])
        assertTrue(resolved.problems.single().contains("RETRO_TURBO"))
    }

    @Test
    fun `bindings for a different controller are ignored, with a note`() {
        val resolved = resolve(configOf(mapOf("KEYCODE_BUTTON_A" to "RETRO_B"), descriptor = OTHER_PAD))

        assertEquals(DEFAULTS, resolved.bindings)
        assertTrue(resolved.problems.single().contains(OTHER_PAD))
    }

    @Test
    fun `a config with no devices at all is silent`() {
        val resolved = resolve(GameRemapConfig())

        assertEquals(DEFAULTS, resolved.bindings)
        assertTrue(resolved.problems.isEmpty())
    }

    @Test
    fun `analog magnitude is clamped`() {
        assertEquals(1.0f, resolve(configOf(emptyMap(), analogMagnitude = 4f)).analogMagnitude, 0.0001f)
        assertEquals(0.0f, resolve(configOf(emptyMap(), analogMagnitude = -1f)).analogMagnitude, 0.0001f)
        assertEquals(0.5f, resolve(configOf(emptyMap(), analogMagnitude = 0.5f)).analogMagnitude, 0.0001f)
    }

    @Test
    fun `dpadDrivesLeftStick passes through, including when no device matches`() {
        assertTrue(resolve(configOf(emptyMap(), dpadDrivesLeftStick = true)).dpadDrivesLeftStick!!)
        assertTrue(
            resolve(
                configOf(emptyMap(), descriptor = OTHER_PAD, dpadDrivesLeftStick = true),
            ).dpadDrivesLeftStick!!,
        )
    }

    /**
     * Defence in depth, not the primary guard. Since PLAN.md 5.2 a too-new file never gets past
     * [GameRemapConfig.parse], so the resolver should not normally see one. Kept because the
     * resolver also runs on configs built in memory, and a note costs nothing.
     */
    @Test
    fun `a newer config version reaching the resolver is noted rather than dropped`() {
        val config =
            GameRemapConfig(
                version = GameRemapConfig.VERSION + 1,
                devices = mapOf(TACO to DeviceRemap(mapOf("KEYCODE_BUTTON_A" to "RETRO_X"))),
            )

        val resolved = resolve(config)

        // Still applied at this layer: rejection is the store's job, and silently dropping
        // bindings here would be the same invisible failure 5.2 exists to prevent.
        assertEquals(RemapTarget.RETRO_X, resolved.bindings[BUTTON_A])
        assertTrue(resolved.problems.any { it.contains("newer") })
    }

    @Test
    fun `analog targets are usable, which is what a stick-less pad needs`() {
        val resolved =
            resolve(
                configOf(
                    mapOf(
                        "KEYCODE_BUTTON_A" to "ANALOG_LEFT_UP",
                        "KEYCODE_BUTTON_B" to "ANALOG_LEFT_DOWN",
                    ),
                ),
            )

        assertTrue(resolved.bindings[BUTTON_A]!!.isAnalog)
        assertTrue(resolved.bindings[BUTTON_B]!!.isAnalog)
        assertFalse(resolved.bindings[BUTTON_L1]!!.isAnalog)
    }
}
