package com.swordfish.lemuroid.lib.input.remap

/**
 * Turns a [ViewportPlacement] into the pixel bounds the game surface should occupy.
 *
 * Pure, so the whole matrix of presets × orientations × clamping is unit tested. Bounds maths is
 * exactly the kind of thing that looks right and is off by a letterbox, and on a phone the only
 * symptom is "the picture sits slightly wrong", which is miserable to debug by eye.
 *
 * Width is always the full container. The emulator letterboxes inside whatever rectangle it is
 * given, so squeezing the width as well would only add black bars on the sides without making the
 * picture any bigger.
 */
object ViewportCalculator {
    data class Bounds(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
    ) {
        val bottom: Int
            get() = top + height
    }

    /**
     * A viewport smaller than this is not a viewport, it is a mistake — most likely a bad hand
     * edit. Clamping rather than rejecting keeps a broken config from making a game unplayable.
     */
    const val MIN_HEIGHT_PCT = 20

    const val MAX_HEIGHT_PCT = 100

    fun bounds(
        containerWidth: Int,
        containerHeight: Int,
        placement: ViewportPlacement,
    ): Bounds {
        if (containerWidth <= 0 || containerHeight <= 0) {
            return Bounds(0, 0, 0, 0)
        }

        val heightPct = placement.heightPct.coerceIn(MIN_HEIGHT_PCT, MAX_HEIGHT_PCT)
        val height = (containerHeight * heightPct / 100).coerceAtMost(containerHeight)

        val anchored =
            when (placement.anchor) {
                ViewportPlacement.ANCHOR_TOP -> 0
                ViewportPlacement.ANCHOR_BOTTOM -> containerHeight - height
                // Unknown anchors centre rather than throw: a typo in a hand-edited config should
                // put the picture somewhere sensible, not crash a game.
                else -> (containerHeight - height) / 2
            }

        // The offset is clamped rather than allowed to push the surface off screen. A config that
        // asks for -2000px should hit the top edge, not render the game where it cannot be seen.
        val top = (anchored + placement.offsetYPx).coerceIn(0, containerHeight - height)

        return Bounds(left = 0, top = top, width = containerWidth, height = height)
    }
}

/**
 * The presets offered in the UI.
 *
 * `TOP_TWO_THIRDS` is the one that matters for this project: it is what leaves the picture fully
 * visible above a Pocket Taco clipped to the bottom of the phone.
 */
enum class ViewportPreset(
    val heightPct: Int,
    val anchor: String,
) {
    FULL(100, ViewportPlacement.ANCHOR_CENTER),
    TOP_TWO_THIRDS(67, ViewportPlacement.ANCHOR_TOP),
    TOP_HALF(50, ViewportPlacement.ANCHOR_TOP),
    ;

    fun toPlacement(offsetYPx: Int = 0): ViewportPlacement =
        ViewportPlacement(anchor = anchor, heightPct = heightPct, offsetYPx = offsetYPx)

    companion object {
        /** The closest preset to a placement, or null when it has been dragged off any of them. */
        fun matching(placement: ViewportPlacement): ViewportPreset? =
            entries.firstOrNull {
                it.heightPct == placement.heightPct &&
                    it.anchor == placement.anchor &&
                    placement.offsetYPx == 0
            }
    }
}
