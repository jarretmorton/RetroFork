package com.swordfish.lemuroid.lib.input.remap

/**
 * Controllers that physically cover part of the screen, and therefore want a reduced viewport by
 * default rather than the full one.
 *
 * What that reduced viewport *is* deliberately lives in the game screen's layout, not here: it is
 * the rectangle the touch controls already leave for the picture, reserved rather than recomputed.
 * A percentage here would be a second, drifting definition of the same thing.
 *
 * **Matched on vendor and product, not on the descriptor recorded in `docs/taco-buttons.json`.**
 * PLAN.md 4.3 says descriptor, but a descriptor identifies one physical unit — a second Pocket
 * Taco, or the same one after a factory reset, would produce a different string and silently miss
 * the default. Vendor and product identify the *model*, which is what the rule is actually about.
 * The recorded descriptor stays useful as evidence of what was tested; it is just the wrong key
 * for this.
 */
object ClipOnPads {
    /** GameSir Pocket / Pocket Taco — vendor 0x3537, product 0x1132, from the Gate 6 capture. */
    private const val GAMESIR_VENDOR = 13623
    private const val GAMESIR_POCKET_PRODUCT = 4402

    private val KNOWN: Set<Pair<Int, Int>> =
        setOf(GAMESIR_VENDOR to GAMESIR_POCKET_PRODUCT)

    fun isClipOn(
        vendorId: Int,
        productId: Int,
    ): Boolean = (vendorId to productId) in KNOWN
}
