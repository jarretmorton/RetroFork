package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipOnPadsTest {
    @Test
    fun `the pocket taco is recognised by vendor and product`() {
        // Values straight out of docs/taco-buttons.json.
        assertTrue(ClipOnPads.isClipOn(13623, 4402))
    }

    @Test
    fun `other pads are not treated as clip-ons`() {
        assertFalse(ClipOnPads.isClipOn(0, 0))
        assertFalse(ClipOnPads.isClipOn(13623, 1))
        assertFalse(ClipOnPads.isClipOn(1, 4402))
    }
}
