package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewportCalculatorTest {
    private companion object {
        // A phone-shaped container and its rotation, so every case is checked both ways up.
        const val PORTRAIT_W = 1080
        const val PORTRAIT_H = 2340
        const val LANDSCAPE_W = 2340
        const val LANDSCAPE_H = 1080
    }

    private fun portrait(placement: ViewportPlacement) =
        ViewportCalculator.bounds(PORTRAIT_W, PORTRAIT_H, placement)

    private fun landscape(placement: ViewportPlacement) =
        ViewportCalculator.bounds(LANDSCAPE_W, LANDSCAPE_H, placement)

    @Test
    fun `full fills the container in both orientations`() {
        val p = ViewportPreset.FULL.toPlacement()

        assertEquals(ViewportCalculator.Bounds(0, 0, PORTRAIT_W, PORTRAIT_H), portrait(p))
        assertEquals(ViewportCalculator.Bounds(0, 0, LANDSCAPE_W, LANDSCAPE_H), landscape(p))
    }

    @Test
    fun `top two thirds sits against the top edge`() {
        val bounds = portrait(ViewportPreset.TOP_TWO_THIRDS.toPlacement())

        assertEquals(0, bounds.top)
        assertEquals(PORTRAIT_H * 67 / 100, bounds.height)
        // The point of the preset: the bottom third is free for the pad.
        assertTrue(bounds.bottom < PORTRAIT_H)
    }

    @Test
    fun `top half sits against the top edge and takes half the height`() {
        val bounds = portrait(ViewportPreset.TOP_HALF.toPlacement())

        assertEquals(0, bounds.top)
        assertEquals(PORTRAIT_H / 2, bounds.height)
    }

    @Test
    fun `width is always the full container, since the core letterboxes inside it`() {
        ViewportPreset.entries.forEach {
            assertEquals(PORTRAIT_W, portrait(it.toPlacement()).width)
            assertEquals(LANDSCAPE_W, landscape(it.toPlacement()).width)
        }
    }

    @Test
    fun `bottom anchor sits against the bottom edge`() {
        val bounds =
            portrait(ViewportPlacement(ViewportPlacement.ANCHOR_BOTTOM, heightPct = 50))

        assertEquals(PORTRAIT_H, bounds.bottom)
    }

    @Test
    fun `center anchor leaves equal margins`() {
        val bounds =
            portrait(ViewportPlacement(ViewportPlacement.ANCHOR_CENTER, heightPct = 50))

        assertEquals(PORTRAIT_H - bounds.bottom, bounds.top)
    }

    @Test
    fun `an unknown anchor centers rather than throwing`() {
        // A typo in a hand-edited config should put the picture somewhere sensible.
        val bounds = portrait(ViewportPlacement("sideways", heightPct = 50))

        assertEquals(PORTRAIT_H - bounds.bottom, bounds.top)
    }

    @Test
    fun `a positive offset moves the viewport down`() {
        val base = portrait(ViewportPreset.TOP_HALF.toPlacement())
        val moved = portrait(ViewportPreset.TOP_HALF.toPlacement(offsetYPx = 100))

        assertEquals(base.top + 100, moved.top)
        assertEquals(base.height, moved.height)
    }

    @Test
    fun `an offset cannot push the viewport off the top`() {
        val bounds = portrait(ViewportPreset.TOP_HALF.toPlacement(offsetYPx = -5000))

        assertEquals(0, bounds.top)
    }

    @Test
    fun `an offset cannot push the viewport off the bottom`() {
        val bounds = portrait(ViewportPreset.TOP_HALF.toPlacement(offsetYPx = 5000))

        assertEquals(PORTRAIT_H, bounds.bottom)
        assertEquals(PORTRAIT_H / 2, bounds.height)
    }

    @Test
    fun `a full-height viewport ignores any offset, since there is nowhere to move`() {
        val bounds = portrait(ViewportPreset.FULL.toPlacement(offsetYPx = 400))

        assertEquals(0, bounds.top)
        assertEquals(PORTRAIT_H, bounds.height)
    }

    @Test
    fun `a nonsense height is clamped rather than rejected`() {
        // A broken config must not make a game unplayable.
        assertEquals(
            PORTRAIT_H * ViewportCalculator.MIN_HEIGHT_PCT / 100,
            portrait(ViewportPlacement(heightPct = 1)).height,
        )
        assertEquals(PORTRAIT_H, portrait(ViewportPlacement(heightPct = 900)).height)
        assertEquals(
            PORTRAIT_H * ViewportCalculator.MIN_HEIGHT_PCT / 100,
            portrait(ViewportPlacement(heightPct = -50)).height,
        )
    }

    @Test
    fun `a zero-sized container yields empty bounds instead of dividing by zero`() {
        val placement = ViewportPreset.TOP_HALF.toPlacement()

        assertEquals(ViewportCalculator.Bounds(0, 0, 0, 0), ViewportCalculator.bounds(0, 0, placement))
        assertEquals(ViewportCalculator.Bounds(0, 0, 0, 0), ViewportCalculator.bounds(1080, 0, placement))
        assertEquals(ViewportCalculator.Bounds(0, 0, 0, 0), ViewportCalculator.bounds(0, 2340, placement))
    }

    @Test
    fun `bounds never leave the container, across every preset and both orientations`() {
        ViewportPreset.entries.forEach { preset ->
            listOf(-9999, -100, 0, 100, 9999).forEach { offset ->
                val p = preset.toPlacement(offsetYPx = offset)

                portrait(p).let {
                    assertTrue("$preset $offset portrait top", it.top >= 0)
                    assertTrue("$preset $offset portrait bottom", it.bottom <= PORTRAIT_H)
                }
                landscape(p).let {
                    assertTrue("$preset $offset landscape top", it.top >= 0)
                    assertTrue("$preset $offset landscape bottom", it.bottom <= LANDSCAPE_H)
                }
            }
        }
    }

    @Test
    fun `a preset round-trips to itself`() {
        ViewportPreset.entries.forEach {
            assertEquals(it, ViewportPreset.matching(it.toPlacement()))
        }
    }

    @Test
    fun `a dragged placement matches no preset`() {
        assertNull(ViewportPreset.matching(ViewportPreset.TOP_HALF.toPlacement(offsetYPx = 40)))
        assertNull(ViewportPreset.matching(ViewportPlacement(ViewportPlacement.ANCHOR_TOP, 58, 0)))
    }
}
