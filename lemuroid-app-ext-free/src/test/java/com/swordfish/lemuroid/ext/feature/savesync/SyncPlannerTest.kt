package com.swordfish.lemuroid.ext.feature.savesync

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The differ decides whether a save gets overwritten. Getting it wrong destroys progress
 * silently, and the emulator smoke test does not run on this repo's CI — so this is the layer
 * that has to be right before a human ever installs anything.
 */
class SyncPlannerTest {
    private val base = 1_700_000_000_000L

    @Test
    fun `remote only is downloaded`() {
        assertEquals(
            SyncPlanner.Action.DOWNLOAD_NEW,
            SyncPlanner.decide(remoteLastModified = base, localLastModified = null),
        )
    }

    @Test
    fun `local only is uploaded`() {
        assertEquals(
            SyncPlanner.Action.UPLOAD_NEW,
            SyncPlanner.decide(remoteLastModified = null, localLastModified = base),
        )
    }

    @Test
    fun `newer local wins`() {
        assertEquals(
            SyncPlanner.Action.UPLOAD_UPDATED,
            SyncPlanner.decide(remoteLastModified = base, localLastModified = base + 60_000),
        )
    }

    @Test
    fun `newer remote wins`() {
        assertEquals(
            SyncPlanner.Action.DOWNLOAD_UPDATED,
            SyncPlanner.decide(remoteLastModified = base + 60_000, localLastModified = base),
        )
    }

    @Test
    fun `identical timestamps do nothing`() {
        assertEquals(
            SyncPlanner.Action.NOTHING,
            SyncPlanner.decide(remoteLastModified = base, localLastModified = base),
        )
    }

    /**
     * Graph stores no sub-second component. Without second-precision comparison a file would
     * differ from its own uploaded copy and ping-pong between the two sides forever.
     */
    @Test
    fun `sub-second differences are not a change`() {
        assertEquals(
            SyncPlanner.Action.NOTHING,
            SyncPlanner.decide(remoteLastModified = base, localLastModified = base + 999),
        )
    }

    @Test
    fun `absent on both sides does nothing`() {
        assertEquals(SyncPlanner.Action.NOTHING, SyncPlanner.decide(null, null))
    }

    @Test
    fun `a null filter keeps every key`() {
        val keys = setOf("snes/Mario.srm", "gba/Zelda.srm")
        assertEquals(keys, SyncPlanner.filterKeys(keys, null))
    }

    @Test
    fun `filtering keeps only the selected systems`() {
        val keys = setOf("snes/Mario.srm", "gba/Zelda.srm", "n64/Mario64.state")
        assertEquals(
            setOf("snes/Mario.srm", "n64/Mario64.state"),
            SyncPlanner.filterKeys(keys, setOf("snes", "n64")),
        )
    }

    /** "snes" must not match a directory called "snestalgia". */
    @Test
    fun `filtering does not match a system id by prefix alone`() {
        val keys = setOf("snes/Mario.srm", "snestalgia/Other.srm")
        assertEquals(setOf("snes/Mario.srm"), SyncPlanner.filterKeys(keys, setOf("snes")))
    }
}
