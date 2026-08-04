package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A config from a future build must be refused, not half-read.
 *
 * `ignoreUnknownKeys` is what makes hand-editing forgiving, and it is exactly what makes this
 * dangerous: without the version check a v2 file parses *successfully* with its v2-only keys
 * dropped, producing a config that differs from what the file says.
 */
class GameRemapConfigVersionTest {
    @Test
    fun `the current version parses`() {
        val json = """{"version":${GameRemapConfig.VERSION},"devices":{}}"""
        assertTrue(GameRemapConfig.parse(json) is GameRemapConfig.ParseResult.Success)
    }

    @Test
    fun `an older version still parses, since only newer is dangerous`() {
        val json = """{"version":1,"devices":{}}"""
        assertTrue(GameRemapConfig.parse(json) is GameRemapConfig.ParseResult.Success)
    }

    @Test
    fun `a missing version is treated as current, since hand-written files omit it`() {
        val json = """{"devices":{}}"""
        assertTrue(GameRemapConfig.parse(json) is GameRemapConfig.ParseResult.Success)
    }

    /**
     * Derived from [GameRemapConfig.VERSION] rather than written as a literal. A hardcoded 2 here
     * passed until the schema reached 2, then failed — which is the test breaking on a change it
     * was supposed to be indifferent to.
     */
    @Test
    fun `a newer schema is refused and reports its version`() {
        val newer = GameRemapConfig.VERSION + 1
        val json = """{"version":$newer,"devices":{},"somethingNew":true}"""
        val result = GameRemapConfig.parse(json)

        assertTrue(result is GameRemapConfig.ParseResult.TooNew)
        assertEquals(newer, (result as GameRemapConfig.ParseResult.TooNew).version)
    }

    @Test
    fun `a newer schema does not leak through the convenience reader`() {
        val newer = GameRemapConfig.VERSION + 1
        assertNull(GameRemapConfig.fromJsonOrNull("""{"version":$newer,"devices":{}}"""))
    }

    @Test
    fun `garbage is malformed rather than too new`() {
        assertEquals(GameRemapConfig.ParseResult.Malformed, GameRemapConfig.parse("not json at all"))
    }
}
