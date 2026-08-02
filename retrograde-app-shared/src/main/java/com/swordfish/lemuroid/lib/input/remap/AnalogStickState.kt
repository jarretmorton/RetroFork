package com.swordfish.lemuroid.lib.input.remap

/**
 * Turns button presses into stick deflection.
 *
 * This exists because the Pocket Taco has no sticks at all, so on N64/PSP/DS/3DS the only way to
 * produce analog input is to synthesise it from buttons. It is deliberately a small state machine
 * rather than inline handling in the input flow: the interesting cases — opposing directions held
 * together, a direction released while its opposite is still down, the same direction bound to two
 * buttons — are all off-by-one-shaped and none of them are diagnosable from a phone.
 *
 * Pure and Android-free so all of that is covered by unit tests.
 */
class AnalogStickState {
    /** Deflection on each axis, in the libretro convention: x right-positive, y **down**-positive. */
    data class Deflection(val x: Float, val y: Float) {
        val isCentered: Boolean
            get() = x == 0f && y == 0f
    }

    /**
     * Which physical keys are currently holding each direction. Counting keys rather than a
     * boolean matters when two buttons are bound to the same direction: releasing one must not
     * cancel the other.
     */
    private val held = mutableMapOf<RemapTarget, MutableSet<Int>>()

    fun press(
        target: RemapTarget,
        keyCode: Int,
    ) {
        if (!target.isAnalog) return
        held.getOrPut(target) { mutableSetOf() }.add(keyCode)
    }

    fun release(
        target: RemapTarget,
        keyCode: Int,
    ) {
        if (!target.isAnalog) return
        held[target]?.remove(keyCode)
        if (held[target]?.isEmpty() == true) {
            held.remove(target)
        }
    }

    fun releaseAll() {
        held.clear()
    }

    fun isHeld(target: RemapTarget): Boolean = held[target]?.isNotEmpty() == true

    /**
     * @param magnitude how far a held direction pushes the stick, 0..1.
     * @return deflection for the left stick.
     */
    fun leftStick(magnitude: Float): Deflection =
        deflection(
            magnitude,
            RemapTarget.ANALOG_LEFT_UP,
            RemapTarget.ANALOG_LEFT_DOWN,
            RemapTarget.ANALOG_LEFT_LEFT,
            RemapTarget.ANALOG_LEFT_RIGHT,
        )

    fun rightStick(magnitude: Float): Deflection =
        deflection(
            magnitude,
            RemapTarget.ANALOG_RIGHT_UP,
            RemapTarget.ANALOG_RIGHT_DOWN,
            RemapTarget.ANALOG_RIGHT_LEFT,
            RemapTarget.ANALOG_RIGHT_RIGHT,
        )

    private fun deflection(
        magnitude: Float,
        up: RemapTarget,
        down: RemapTarget,
        left: RemapTarget,
        right: RemapTarget,
    ): Deflection {
        val clamped = magnitude.coerceIn(0f, 1f)

        // Opposing directions cancel to zero rather than one winning. A pad held in both
        // directions is not expressing an intent, and picking a winner would make the stick
        // stick — the input would survive releasing the button the user thinks is active.
        val x = axis(left, right, clamped)
        val y = axis(up, down, clamped)

        return Deflection(x, y)
    }

    private fun axis(
        negative: RemapTarget,
        positive: RemapTarget,
        magnitude: Float,
    ): Float {
        val negativeHeld = isHeld(negative)
        val positiveHeld = isHeld(positive)

        return when {
            negativeHeld == positiveHeld -> 0f
            positiveHeld -> magnitude
            else -> -magnitude
        }
    }
}
