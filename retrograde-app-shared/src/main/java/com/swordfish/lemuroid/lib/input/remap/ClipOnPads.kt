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

    /** As advertised over Bluetooth — "GameSir-Pocket 1" in the Gate 6 capture. */
    private val KNOWN_NAME_PREFIXES = listOf("GameSir-Pocket")

    fun isClipOn(
        vendorId: Int,
        productId: Int,
    ): Boolean = (vendorId to productId) in KNOWN

    /**
     * The Bluetooth advertised name, for the one moment vendor and product are not available yet.
     *
     * A second key for the same question, which is normally a mistake — but `ACL_CONNECTED` arrives
     * before the HID device is registered, so at that instant there is no `InputDevice` to read a
     * vendor and product from. A Bluetooth name still identifies the *model* rather than the unit,
     * which is the property [isClipOn] is chosen for, so the two keys agree about what they are
     * asking. Everywhere an `InputDevice` exists, use [isClipOn] instead.
     *
     * Prefix rather than equality: the pad advertises as "GameSir-Pocket 1", the trailing number
     * being a pairing slot rather than part of the model.
     */
    fun isClipOnBluetoothName(name: String?): Boolean =
        name != null && KNOWN_NAME_PREFIXES.any { name.startsWith(it, ignoreCase = true) }
}
