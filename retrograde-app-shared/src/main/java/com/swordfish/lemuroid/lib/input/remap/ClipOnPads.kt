package com.swordfish.lemuroid.lib.input.remap

/**
 * Controllers that physically cover part of the screen, and therefore want a reduced viewport by
 * default rather than the full one.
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

    /**
     * What a clip-on pad should default to when a game has no viewport of its own.
     *
     * Portrait only: the pad covers the bottom of a portrait screen, and in landscape it sits
     * off to the sides where it obscures nothing.
     */
    fun defaultPlacement(isLandscape: Boolean): ViewportPlacement? =
        if (isLandscape) null else ViewportPreset.TOP_TWO_THIRDS.toPlacement()
}
