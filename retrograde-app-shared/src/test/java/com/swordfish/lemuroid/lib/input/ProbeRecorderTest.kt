package com.swordfish.lemuroid.lib.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeRecorderTest {
    private fun ProbeRecorder.press(
        keyCode: Int,
        repeatCount: Int = 0,
        descriptor: String = "desc-a",
    ) = recordKey(
        deviceDescriptor = descriptor,
        deviceName = "Pocket Taco",
        keyCode = keyCode,
        keyCodeName = "KEYCODE_$keyCode",
        scanCode = keyCode + 100,
        repeatCount = repeatCount,
    )

    private fun ProbeRecorder.move(
        value: Float,
        axis: Int = 15,
        descriptor: String = "desc-a",
    ) = recordAxis(
        deviceDescriptor = descriptor,
        deviceName = "Pocket Taco",
        axis = axis,
        axisName = "AXIS_HAT_X",
        value = value,
    )

    @Test
    fun `a press is recorded`() {
        val recorder = ProbeRecorder()

        val press = recorder.press(96)

        assertNotNull(press)
        assertEquals(96, press!!.keyCode)
        assertEquals(196, press.scanCode)
    }

    @Test
    fun `held buttons do not flood the capture`() {
        val recorder = ProbeRecorder()

        recorder.press(96, repeatCount = 0)
        repeat(50) { recorder.press(96, repeatCount = it + 1) }

        assertEquals(1, recorder.rowsNewestFirst().size)
    }

    @Test
    fun `pressing the same button twice records twice`() {
        val recorder = ProbeRecorder()

        recorder.press(96)
        recorder.press(96)

        assertEquals(2, recorder.rowsNewestFirst().size)
    }

    @Test
    fun `an axis excursion records once while held`() {
        val recorder = ProbeRecorder()

        assertNotNull(recorder.move(1.0f))
        repeat(30) { assertNull(recorder.move(1.0f)) }

        assertEquals(1, recorder.rowsNewestFirst().size)
    }

    @Test
    fun `returning through the dead zone rearms the axis`() {
        val recorder = ProbeRecorder()

        recorder.move(1.0f)
        recorder.move(0.0f)

        assertNotNull(recorder.move(1.0f))
        assertEquals(2, recorder.rowsNewestFirst().size)
    }

    @Test
    fun `dead zone movement is ignored`() {
        val recorder = ProbeRecorder()

        assertNull(recorder.move(0.1f))
        assertNull(recorder.move(-0.49f))

        assertTrue(recorder.isEmpty())
    }

    @Test
    fun `flipping straight to the opposite extreme still records`() {
        val recorder = ProbeRecorder()

        // A D-pad snapping left-to-right never reports a value inside the dead zone.
        assertNotNull(recorder.move(1.0f))
        val opposite = recorder.move(-1.0f)

        assertNotNull(opposite)
        assertEquals("negative", opposite!!.direction)
    }

    @Test
    fun `the same axis on a second device is tracked independently`() {
        val recorder = ProbeRecorder()

        assertNotNull(recorder.move(1.0f, descriptor = "desc-a"))
        assertNotNull(recorder.move(1.0f, descriptor = "desc-b"))
    }

    @Test
    fun `rows come back newest first across keys and axes`() {
        val recorder = ProbeRecorder()

        recorder.press(96)
        recorder.move(1.0f)
        recorder.press(97)

        val rows = recorder.rowsNewestFirst()

        assertEquals(3, rows.size)
        assertTrue(rows[0] is ProbeRow.Key)
        assertTrue(rows[1] is ProbeRow.Axis)
        assertEquals(2, rows[0].order)
    }

    @Test
    fun `every descriptor seen survives into the capture`() {
        val recorder = ProbeRecorder()

        // The whole point of recording devices: a pad that splits its buttons and its motion
        // across two InputDevices must show both, or the resolver will only bind half of it.
        listOf("desc-a", "desc-b").forEach {
            recorder.noteDevice(
                ProbeDevice(
                    descriptor = it,
                    name = "Pocket Taco",
                    deviceId = 1,
                    vendorId = 0x1234,
                    productId = 0x5678,
                    sources = listOf("gamepad"),
                    motionAxes = listOf("AXIS_HAT_X"),
                ),
            )
        }

        val capture = recorder.build("0.27", "Pixel", "15")

        assertEquals(listOf("desc-a", "desc-b"), capture.devices.map { it.descriptor })
    }

    @Test
    fun `a device seen again does not duplicate`() {
        val recorder = ProbeRecorder()
        val device =
            ProbeDevice(
                descriptor = "desc-a",
                name = "Pocket Taco",
                deviceId = 1,
                vendorId = 0,
                productId = 0,
                sources = emptyList(),
                motionAxes = emptyList(),
            )

        recorder.noteDevice(device)
        recorder.noteDevice(device)

        assertEquals(1, recorder.build("0.27", "Pixel", "15").devices.size)
    }

    @Test
    fun `the capture round-trips through json`() {
        val recorder = ProbeRecorder()
        recorder.noteDevice(
            ProbeDevice("desc-a", "Pocket Taco", 4, 0x1234, 0x5678, listOf("gamepad"), listOf("AXIS_HAT_X")),
        )
        recorder.press(96)
        recorder.move(-1.0f)

        val capture = recorder.build("0.27", "Pixel 8", "15")
        val restored = ProbeCapture.fromJson(ProbeCapture.toJson(capture))

        assertEquals(capture, restored)
        assertEquals(ProbeCapture.VERSION, restored.version)
    }

    @Test
    fun `clear drops the capture but keeps the devices`() {
        val recorder = ProbeRecorder()
        recorder.noteDevice(
            ProbeDevice("desc-a", "Pocket Taco", 4, 0, 0, emptyList(), emptyList()),
        )
        recorder.press(96)

        recorder.clear()

        assertTrue(recorder.isEmpty())
        assertEquals(1, recorder.build("0.27", "Pixel", "15").devices.size)
    }

    @Test
    fun `clear restarts numbering so a retry reads as a fresh sequence`() {
        val recorder = ProbeRecorder()
        recorder.press(96)
        recorder.press(97)

        recorder.clear()
        val press = recorder.press(96)

        assertEquals(0, press!!.order)
    }
}
