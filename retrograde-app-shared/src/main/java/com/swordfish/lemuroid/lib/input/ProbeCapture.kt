package com.swordfish.lemuroid.lib.input

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The record a controller probe run produces.
 *
 * This is the input to every remapping decision in Phase 3, so it captures more than the button
 * that was pressed: a pad like the GameSir Pocket Taco can enumerate as *several* `InputDevice`s
 * (one for buttons, one for motion, sometimes a third for consumer-control keys), and a binding
 * resolver that keys off a single descriptor would silently drop half the pad. Recording every
 * descriptor seen is what makes that visible.
 *
 * Kept free of `android.view.KeyEvent` deliberately: names are resolved by the caller and passed
 * in as strings, so the whole model round-trips on the JVM under unit test.
 */
@Serializable
data class ProbeDevice(
    val descriptor: String,
    val name: String,
    val deviceId: Int,
    val vendorId: Int,
    val productId: Int,
    val sources: List<String>,
    val motionAxes: List<String>,
)

@Serializable
data class ProbeKeyPress(
    val order: Int,
    val deviceDescriptor: String,
    val deviceName: String,
    val keyCode: Int,
    val keyCodeName: String,
    val scanCode: Int,
)

/**
 * A single axis excursion. D-pads on many pads arrive as `AXIS_HAT_X/Y` rather than
 * `KEYCODE_DPAD_*`, and shoulder triggers as `AXIS_LTRIGGER`/`AXIS_BRAKE`, so a key-only probe
 * would report those buttons as dead.
 */
@Serializable
data class ProbeAxisMove(
    val order: Int,
    val deviceDescriptor: String,
    val deviceName: String,
    val axis: Int,
    val axisName: String,
    val direction: String,
    val value: Float,
)

@Serializable
data class ProbeCapture(
    val version: Int = VERSION,
    val app: String,
    val device: String,
    val androidRelease: String,
    val devices: List<ProbeDevice>,
    val keys: List<ProbeKeyPress>,
    val axes: List<ProbeAxisMove>,
) {
    companion object {
        const val VERSION = 1

        private val json = Json { prettyPrint = true }

        fun toJson(capture: ProbeCapture): String = json.encodeToString(serializer(), capture)

        fun fromJson(text: String): ProbeCapture = json.decodeFromString(serializer(), text)
    }
}

/**
 * Accumulates a probe run.
 *
 * Two filters carry the weight here. Key repeats are dropped, because holding a button for the
 * two seconds the gate script asks for would otherwise bury the sequence under a hundred
 * identical rows. Axis moves are recorded once per direction, on the crossing into
 * [AXIS_THRESHOLD], because a single D-pad press emits a continuous stream of motion events and
 * only the fact that the axis went positive is interesting.
 */
class ProbeRecorder {
    private val devices = LinkedHashMap<String, ProbeDevice>()
    private val keys = mutableListOf<ProbeKeyPress>()
    private val axes = mutableListOf<ProbeAxisMove>()

    /**
     * The direction each axis is currently displaced in, so a held direction records once rather
     * than every frame. Absent means the axis is in the dead zone.
     */
    private val axisDirections = mutableMapOf<String, String>()

    private var order = 0

    fun noteDevice(device: ProbeDevice) {
        devices[device.descriptor] = device
    }

    /**
     * @return the press if it was recorded, or null if it was a repeat.
     */
    fun recordKey(
        deviceDescriptor: String,
        deviceName: String,
        keyCode: Int,
        keyCodeName: String,
        scanCode: Int,
        repeatCount: Int,
    ): ProbeKeyPress? {
        if (repeatCount > 0) {
            return null
        }

        val press =
            ProbeKeyPress(
                order = order++,
                deviceDescriptor = deviceDescriptor,
                deviceName = deviceName,
                keyCode = keyCode,
                keyCodeName = keyCodeName,
                scanCode = scanCode,
            )

        keys += press
        return press
    }

    /**
     * @return the move if this is a fresh excursion, or null while the axis is still held or
     *   sitting in the dead zone.
     */
    fun recordAxis(
        deviceDescriptor: String,
        deviceName: String,
        axis: Int,
        axisName: String,
        value: Float,
    ): ProbeAxisMove? {
        val direction =
            when {
                value >= AXIS_THRESHOLD -> "positive"
                value <= -AXIS_THRESHOLD -> "negative"
                else -> null
            }

        val heldKey = "$deviceDescriptor/$axis"

        if (direction == null) {
            // Back in the dead zone: forget the displacement so the next one registers.
            axisDirections -= heldKey
            return null
        }

        // Tracking the current direction rather than a set of directions-seen covers both cases
        // that matter: releasing and pressing the same way again, and a D-pad snapping to the
        // opposite extreme without ever reporting a value inside the dead zone.
        if (axisDirections[heldKey] == direction) {
            return null
        }

        axisDirections[heldKey] = direction

        val move =
            ProbeAxisMove(
                order = order++,
                deviceDescriptor = deviceDescriptor,
                deviceName = deviceName,
                axis = axis,
                axisName = axisName,
                direction = direction,
                value = value,
            )

        axes += move
        return move
    }

    fun clear() {
        keys.clear()
        axes.clear()
        axisDirections.clear()
        order = 0
    }

    fun isEmpty(): Boolean = keys.isEmpty() && axes.isEmpty()

    /** Newest first, because the interesting row is the one just pressed. */
    fun rowsNewestFirst(): List<ProbeRow> =
        (keys.map { ProbeRow.Key(it) } + axes.map { ProbeRow.Axis(it) })
            .sortedByDescending { it.order }

    fun build(
        app: String,
        device: String,
        androidRelease: String,
    ): ProbeCapture =
        ProbeCapture(
            app = app,
            device = device,
            androidRelease = androidRelease,
            devices = devices.values.toList(),
            keys = keys.toList(),
            axes = axes.toList(),
        )

    companion object {
        const val AXIS_THRESHOLD = 0.5f
    }
}

sealed class ProbeRow {
    abstract val order: Int

    data class Key(val press: ProbeKeyPress) : ProbeRow() {
        override val order: Int = press.order
    }

    data class Axis(val move: ProbeAxisMove) : ProbeRow() {
        override val order: Int = move.order
    }
}
