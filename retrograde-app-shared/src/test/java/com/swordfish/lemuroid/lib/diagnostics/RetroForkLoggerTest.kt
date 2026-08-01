package com.swordfish.lemuroid.lib.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The log is the only diagnostic channel this project has — there is no adb. Unbounded growth
 * would eventually fill the user's storage; rotating too eagerly would throw away the lines that
 * explain a crash.
 */
class RetroForkLoggerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `a log under the cap is left alone`() {
        val log = temporaryFolder.newFile("retrofork.log")
        log.writeText("a".repeat(100))

        val rotated = RetroForkLogger.rotateIfNeeded(log, maxBytes = 1000)

        assertFalse(rotated)
        assertTrue(log.exists())
        assertEquals(100, log.length())
    }

    @Test
    fun `a log at the cap rotates to a numbered generation`() {
        val log = temporaryFolder.newFile("retrofork.log")
        log.writeText("a".repeat(1000))

        val rotated = RetroForkLogger.rotateIfNeeded(log, maxBytes = 1000)

        assertTrue(rotated)
        assertFalse("The live log should have been moved aside", log.exists())

        val previous = temporaryFolder.root.resolve("retrofork.log.1")
        assertTrue(previous.exists())
        assertEquals(1000, previous.length())
    }

    @Test
    fun `only one previous generation is kept`() {
        val previous = temporaryFolder.newFile("retrofork.log.1")
        previous.writeText("older content that should be dropped")

        val log = temporaryFolder.newFile("retrofork.log")
        log.writeText("b".repeat(1000))

        RetroForkLogger.rotateIfNeeded(log, maxBytes = 1000)

        val rotatedInPlace = temporaryFolder.root.resolve("retrofork.log.1")
        assertEquals(1000, rotatedInPlace.length())
        assertEquals("b".repeat(1000), rotatedInPlace.readText())
        assertFalse(
            "Rotation must not accumulate generations",
            temporaryFolder.root.resolve("retrofork.log.2").exists(),
        )
    }

    @Test
    fun `rotating a log that does not exist yet is harmless`() {
        val missing = temporaryFolder.root.resolve("retrofork.log")

        assertFalse(RetroForkLogger.rotateIfNeeded(missing, maxBytes = 1000))
    }
}
