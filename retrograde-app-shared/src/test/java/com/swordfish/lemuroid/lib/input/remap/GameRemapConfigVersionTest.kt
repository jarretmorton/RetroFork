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
        val json = """{"version":1,"devices":{}}"""
        assertTrue(GameRemapConfig.parse(json) is GameRemapConfig.ParseResult.Success)
    }

    @Test
    fun `a missing version is treated as current, since hand-written files omit it`() {
        val json = """{"devices":{}}"""
        assertTrue(GameRemapConfig.parse(json) is GameRemapConfig.ParseResult.Success)
    }

    @Test
    fun `a newer schema is refused and reports its version`() {
        val json = """{"version":2,"devices":{},"somethingNew":true}"""
        val result = GameRemapConfig.parse(json)

        assertTrue(result is GameRemapConfig.ParseResult.TooNew)
        assertEquals(2, (result as GameRemapConfig.ParseResult.TooNew).version)
    }

    @Test
    fun `a newer schema does not leak through the convenience reader`() {
        assertNull(GameRemapConfig.fromJsonOrNull("""{"version":99,"devices":{}}"""))
    }

    @Test
    fun `garbage is malformed rather than too new`() {
        assertEquals(GameRemapConfig.ParseResult.Malformed, GameRemapConfig.parse("not json at all"))
    }
}
