package com.swordfish.lemuroid.lib.input.remap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalogStickStateTest {
    private val state = AnalogStickState()

    private fun left(magnitude: Float = 1.0f) = state.leftStick(magnitude)

    private fun assertDeflection(
        expectedX: Float,
        expectedY: Float,
        actual: AnalogStickState.Deflection,
    ) {
        assertEquals(expectedX, actual.x, 0.0001f)
        assertEquals(expectedY, actual.y, 0.0001f)
    }

    @Test
    fun `nothing held is centered`() {
        assertTrue(left().isCentered)
    }

    @Test
    fun `up deflects negative on y, matching the libretro convention`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)

        assertDeflection(0f, -1f, left())
    }

    @Test
    fun `down deflects positive on y`() {
        state.press(RemapTarget.ANALOG_LEFT_DOWN, 97)

        assertDeflection(0f, 1f, left())
    }

    @Test
    fun `left and right deflect on x`() {
        state.press(RemapTarget.ANALOG_LEFT_LEFT, 96)
        assertDeflection(-1f, 0f, left())

        state.release(RemapTarget.ANALOG_LEFT_LEFT, 96)
        state.press(RemapTarget.ANALOG_LEFT_RIGHT, 97)
        assertDeflection(1f, 0f, left())
    }

    @Test
    fun `releasing returns the axis to zero`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.release(RemapTarget.ANALOG_LEFT_UP, 96)

        assertTrue(left().isCentered)
    }

    @Test
    fun `opposing directions cancel to zero`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.press(RemapTarget.ANALOG_LEFT_DOWN, 97)

        assertDeflection(0f, 0f, left())
    }

    @Test
    fun `releasing one of two opposing directions restores the other`() {
        // The case that would leave the stick stuck if opposing presses picked a winner.
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.press(RemapTarget.ANALOG_LEFT_DOWN, 97)
        state.release(RemapTarget.ANALOG_LEFT_DOWN, 97)

        assertDeflection(0f, -1f, left())
    }

    @Test
    fun `diagonals deflect both axes`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.press(RemapTarget.ANALOG_LEFT_RIGHT, 97)

        assertDeflection(1f, -1f, left())
    }

    @Test
    fun `two keys bound to one direction survive releasing either`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.press(RemapTarget.ANALOG_LEFT_UP, 99)

        state.release(RemapTarget.ANALOG_LEFT_UP, 96)
        assertDeflection(0f, -1f, left())

        state.release(RemapTarget.ANALOG_LEFT_UP, 99)
        assertTrue(left().isCentered)
    }

    @Test
    fun `releasing a key that was never pressed is harmless`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.release(RemapTarget.ANALOG_LEFT_UP, 12345)

        assertDeflection(0f, -1f, left())
    }

    @Test
    fun `magnitude scales the deflection and is clamped`() {
        state.press(RemapTarget.ANALOG_LEFT_RIGHT, 96)

        assertDeflection(0.5f, 0f, state.leftStick(0.5f))
        assertDeflection(1f, 0f, state.leftStick(4f))
        assertDeflection(0f, 0f, state.leftStick(-1f))
    }

    @Test
    fun `the two sticks are independent`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.press(RemapTarget.ANALOG_RIGHT_RIGHT, 97)

        assertDeflection(0f, -1f, state.leftStick(1f))
        assertDeflection(1f, 0f, state.rightStick(1f))
    }

    @Test
    fun `non-analog targets are ignored rather than tracked`() {
        state.press(RemapTarget.RETRO_A, 96)
        state.press(RemapTarget.ACTION_OPEN_MENU, 97)

        assertTrue(left().isCentered)
        assertFalse(state.isHeld(RemapTarget.RETRO_A))
    }

    @Test
    fun `releaseAll centers everything, for losing focus mid-press`() {
        state.press(RemapTarget.ANALOG_LEFT_UP, 96)
        state.press(RemapTarget.ANALOG_RIGHT_LEFT, 97)

        state.releaseAll()

        assertTrue(state.leftStick(1f).isCentered)
        assertTrue(state.rightStick(1f).isCentered)
    }
}
