package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.graphics.PointF
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.inputclass.getInputClass
import com.swordfish.lemuroid.app.shared.input.remap.RemapBridge
import com.swordfish.lemuroid.app.shared.input.remap.RemapSession
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.kotlin.NTuple2
import com.swordfish.lemuroid.common.kotlin.NTuple3
import com.swordfish.lemuroid.common.kotlin.NTuple4
import com.swordfish.lemuroid.common.kotlin.filterNotNullValues
import com.swordfish.lemuroid.common.kotlin.toIndexedMap
import com.swordfish.lemuroid.common.kotlin.zipOnKeys
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.input.remap.RemapTarget
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.libretrodroid.Controller
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.abs

class GameViewModelInput(
    private val appContext: Context,
    private val system: GameSystem,
    private val systemCoreConfig: SystemCoreConfig,
    private val inputDeviceManager: InputDeviceManager,
    private val controllerConfigsManager: ControllerConfigsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val remapSession: RemapSession,
    private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    private data class SingleAxisEvent(val axis: Int, val action: Int, val keyCode: Int, val port: Int)

    private val controllerConfigsState = MutableStateFlow<Map<Int, ControllerConfig>>(mapOf())
    private val keyEventsFlow: MutableSharedFlow<KeyEvent?> = MutableSharedFlow()
    private val motionEventsFlow: MutableSharedFlow<MotionEvent> = MutableSharedFlow()

    fun getAllTiltConfigurations(): List<TiltConfiguration> {
        return controllerConfigsState.value[0]
            ?.tiltConfigurations
            ?: emptyList()
    }

    fun getControllerConfigState(): Flow<Map<Int, ControllerConfig>> {
        return controllerConfigsState
    }

    private fun sendStickMotions(
        event: MotionEvent,
        port: Int,
    ) {
        if (port < 0) return
        when (event.source) {
            InputDevice.SOURCE_JOYSTICK -> {
                // A per-game override wins over the system's controller config. On a pad with no
                // sticks this is the only way N64 and friends get analog input at all: the merged
                // path feeds one HAT to both the D-pad and the left stick.
                val toLeft =
                    remapSession.dpadDrivesLeftStick
                        ?: (controllerConfigsState.value[port]?.mergeDPADAndLeftStickEvents == true)
                val toRight = remapSession.dpadDrivesRightStick == true

                if (toLeft || toRight) {
                    sendMergedMotionEvents(event, port, toLeft, toRight)
                } else {
                    sendSeparateMotionEvents(event, port)
                }
            }
        }
    }

    /**
     * Handles the targets that are not ordinary button presses.
     *
     * @return true when the event is fully dealt with. `RETRO_*` targets return false so the
     *   caller sends them as key events with the remapped code.
     */
    private fun consumeRemapTarget(
        target: RemapTarget,
        device: InputDevice?,
        keyCode: Int,
        action: Int,
        port: Int?,
    ): Boolean {
        val pressed = action == KeyEvent.ACTION_DOWN

        return when {
            // Explicitly bound to nothing. Swallowed rather than falling through, otherwise it
            // would still reach the emulator as its unmapped self.
            target == RemapTarget.UNBOUND -> true

            target.isAnalog -> {
                if (pressed) {
                    remapSession.analogState.press(target, keyCode)
                } else {
                    remapSession.analogState.release(target, keyCode)
                }
                port?.let { sendSyntheticSticks(device, it) }
                true
            }

            // Fired on press only: an action that also ran on release would trigger twice.
            target.isAction -> {
                if (pressed) {
                    runRemapAction(target)
                }
                true
            }

            else -> false
        }
    }

    private fun runRemapAction(target: RemapTarget) {
        when (target) {
            RemapTarget.ACTION_OPEN_MENU -> sideEffects.showMenu(tilt, this)
            RemapTarget.ACTION_QUICK_SAVE -> sideEffects.saveQuickSave()
            RemapTarget.ACTION_QUICK_LOAD -> sideEffects.loadQuickSave()
            RemapTarget.ACTION_QUIT -> sideEffects.requestSuccessfulFinish()
            else -> Unit
        }
    }

    /**
     * Pushes the synthetic stick state to the emulator. Only ever called from an `ANALOG_*`
     * binding, so a pad with real sticks is untouched by this path.
     */
    private fun sendSyntheticSticks(
        device: InputDevice?,
        port: Int,
    ) {
        val magnitude = remapSession.analogMagnitude(device)
        val left = remapSession.analogState.leftStick(magnitude)
        val right = remapSession.analogState.rightStick(magnitude)

        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, left.x, left.y, port)
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_RIGHT, right.x, right.y, port)
    }

    /**
     * @param toLeft feed the D-pad into the left stick as well, the upstream merge that 21 systems
     *   already use.
     * @param toRight feed it into the right stick instead of the physical one. Only ever set by a
     *   per-game override, since no system wants this by default.
     */
    private fun sendMergedMotionEvents(
        event: MotionEvent,
        port: Int,
        toLeft: Boolean,
        toRight: Boolean,
    ) {
        val hat = retrieveCoordinates(event, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y)
        val stick = retrieveCoordinates(event, MotionEvent.AXIS_X, MotionEvent.AXIS_Y)

        if (toLeft) {
            // One signal drives both, whichever of the two is further from centre.
            val events = listOf(hat, stick)
            val xVal = events.maxByOrNull { abs(it.x) }?.x ?: 0f
            val yVal = events.maxByOrNull { abs(it.y) }?.y ?: 0f

            retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, xVal, yVal, port)
            retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, xVal, yVal, port)
        } else {
            retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, hat.x, hat.y, port)
            retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, stick.x, stick.y, port)
        }

        if (toRight) {
            retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_RIGHT, hat.x, hat.y, port)
        } else {
            sendStickMotion(
                event,
                MOTION_SOURCE_ANALOG_RIGHT,
                MotionEvent.AXIS_Z,
                MotionEvent.AXIS_RZ,
                port,
            )
        }
    }

    private fun sendStickMotion(
        event: MotionEvent,
        source: Int,
        xAxis: Int,
        yAxis: Int,
        port: Int,
    ) {
        val coords = retrieveCoordinates(event, xAxis, yAxis)
        retroGameView.retroGameView?.sendMotionEvent(source, coords.x, coords.y, port)
    }

    private fun sendDPADMotion(
        event: MotionEvent,
        source: Int,
        xAxis: Int,
        yAxis: Int,
        port: Int,
    ) {
        retroGameView.retroGameView?.sendMotionEvent(
            source,
            event.getAxisValue(xAxis),
            event.getAxisValue(yAxis),
            port,
        )
    }

    private fun sendSeparateMotionEvents(
        event: MotionEvent,
        port: Int,
    ) {
        sendDPADMotion(
            event,
            MOTION_SOURCE_DPAD,
            MotionEvent.AXIS_HAT_X,
            MotionEvent.AXIS_HAT_Y,
            port,
        )
        sendStickMotion(
            event,
            MOTION_SOURCE_ANALOG_LEFT,
            MotionEvent.AXIS_X,
            MotionEvent.AXIS_Y,
            port,
        )
        sendStickMotion(
            event,
            MOTION_SOURCE_ANALOG_RIGHT,
            MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RZ,
            port,
        )
    }

    private fun retrieveCoordinates(
        event: MotionEvent,
        xAxis: Int,
        yAxis: Int,
    ): PointF {
        return PointF(event.getAxisValue(xAxis), event.getAxisValue(yAxis))
    }

    fun sendKeyEvent(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (InputKey(keyCode) in event.device.getInputClass().getInputKeys()) {
            scope.launch {
                keyEventsFlow.emit(event)
            }
            return true
        }
        return false
    }

    fun sendMotionEvent(event: MotionEvent): Boolean {
        scope.launch {
            motionEventsFlow.emit(event)
        }
        return true
    }

    fun getEnabledInputDevices(): Flow<List<InputDevice>> {
        return inputDeviceManager.getEnabledInputsObservable()
    }

    private fun updateControllers(controllers: Map<Int, ControllerConfig>) {
        retroGameView.retroGameView
            ?.getControllers()?.toIndexedMap()
            ?.zipOnKeys(controllers, this::findControllerId)
            ?.filterNotNullValues()
            ?.forEach { (port, controllerId) ->
                Timber.i("Controls setting $port to $controllerId")
                retroGameView.retroGameView?.setControllerType(port, controllerId)
            }
    }

    private fun findControllerId(
        supported: Array<Controller>,
        controllerConfig: ControllerConfig,
    ): Int? {
        return supported
            .firstOrNull { controller ->
                sequenceOf(
                    controller.id == controllerConfig.libretroId,
                    controller.description == controllerConfig.libretroDescriptor,
                ).any { it }
            }?.id
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeControllerConfigsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadShortcutsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadKeysFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeVirtualGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeControllersConfigFlow()
        }
    }

    /**
     * Re-reads the per-game remap on every resume, which is what makes an edit in the controls
     * screen apply without quitting the game. Cheap: a few hundred bytes, and only on resume.
     */
    override fun onResume(owner: LifecycleOwner) {
        super.onResume(owner)
        remapSession.invalidate()
    }

    private suspend fun initializeControllerConfigsFlow() {
        retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
        controllerConfigsState.safeCollect {
            updateControllers(it)
        }
    }

    private suspend fun initializeGamePadShortcutsFlow() {
        inputDeviceManager.getGameShortcutsObservable()
            .distinctUntilChanged()
            .safeCollect { allShortcuts ->
                allShortcuts.values
                    .firstNotNullOfOrNull { shortcuts ->
                        shortcuts.firstOrNull { it.type == GameShortcutType.MENU }
                    }
                    ?.let {
                        val message =
                            appContext.resources.getString(
                                R.string.game_toast_settings_button_using_gamepad,
                                it.name,
                            )
                        sideEffects.showToast(message)
                    }
            }
    }

    private suspend fun initializeGamePadKeysFlow() {
        val pressedKeys = mutableSetOf<Int>()

        val filteredKeyEvents =
            keyEventsFlow
                .filterNotNull()
                .filter { it.repeatCount == 0 }
                .map { Triple(it.device, it.action, it.keyCode) }
                .distinctUntilChanged()

        val combinedObservable =
            combine(
                inputDeviceManager.getGameShortcutsObservable(),
                inputDeviceManager.getGamePadsPortMapperObservable(),
                inputDeviceManager.getInputBindingsObservable(),
                filteredKeyEvents,
                ::NTuple4,
            )

        combinedObservable
            .onStart { pressedKeys.clear() }
            .onCompletion { pressedKeys.clear() }
            .safeCollect { (shortcuts, ports, bindings, event) ->
                val (device, action, keyCode) = event
                val port = ports(device)
                val deviceBindings = bindings(device)

                // Per-game remap first: it overrides the device-wide binding, and analog and
                // action targets never reach the emulator as key events at all.
                val target = remapSession.targetFor(device, keyCode, deviceBindings)

                if (target != null && consumeRemapTarget(target, device, keyCode, action, port)) {
                    return@safeCollect
                }

                val bindKeyCode =
                    target?.let { RemapBridge.keyCodeFor(it) }
                        ?: deviceBindings[InputKey(keyCode)]?.keyCode
                        ?: keyCode

                if (port == 0) {
                    if (bindKeyCode == KeyEvent.KEYCODE_BUTTON_MODE && action == KeyEvent.ACTION_DOWN) {
                        sideEffects.showMenu(tilt, this)
                        return@safeCollect
                    }

                    if (action == KeyEvent.ACTION_DOWN) {
                        pressedKeys.add(keyCode)
                    } else if (action == KeyEvent.ACTION_UP) {
                        pressedKeys.remove(keyCode)
                    }

                    shortcuts[device]?.forEach { shortcut ->
                        if (shortcut.keys.isNotEmpty() && pressedKeys.containsAll(shortcut.keys)) {
                            when (shortcut.type) {
                                GameShortcutType.MENU -> sideEffects.showMenu(tilt, this)
                                GameShortcutType.QUICK_LOAD -> sideEffects.loadQuickSave()
                                GameShortcutType.QUICK_SAVE -> sideEffects.saveQuickSave()
                                GameShortcutType.TOGGLE_FAST_FORWARD -> sideEffects.toggleFastForward()
                            }
                            return@safeCollect
                        }
                    }
                }

                port?.let {
                    retroGameView.retroGameView?.sendKeyEvent(action, bindKeyCode, it)
                }
            }
    }

    /**
     * Triggers that arrive as axes rather than as buttons.
     *
     * `AXIS_LTRIGGER`/`AXIS_BRAKE` and their right-hand twins become `BUTTON_L2`/`BUTTON_R2` here.
     * This used to send them **straight to the emulator**, which made a trigger the one input no
     * remap could reach: turning on the global L1/L2 swap rewired L1 to L2 and left the physical
     * L2 still sending L2, so both buttons did the same thing. Now they go through
     * [sendGamePadKey], the same resolution real key events get, so a swap swaps both halves and
     * a per-game binding on a trigger is honoured like any other.
     *
     * Collected with a local `pressed` rather than `scan`, because the dispatch now needs the
     * device and its bindings, and threading those through an accumulator obscured what the
     * accumulator is actually for: an axis reports continuously, so a press is the *edge* between
     * one reading and the next.
     */
    private suspend fun initializeVirtualGamePadMotionsFlow() {
        var pressed = emptySet<SingleAxisEvent>()

        combine(
            inputDeviceManager.getGamePadsPortMapperObservable(),
            inputDeviceManager.getInputBindingsObservable(),
            motionEventsFlow,
            ::NTuple3,
        ).safeCollect { (ports, bindings, event) ->
            val port = ports(event.device) ?: return@safeCollect
            val deviceBindings = bindings(event.device)

            val current =
                event.device.getInputClass().getAxesMap().entries
                    .map { (axis, button) ->
                        val action =
                            if (event.getAxisValue(axis) > 0.5) {
                                KeyEvent.ACTION_DOWN
                            } else {
                                KeyEvent.ACTION_UP
                            }
                        SingleAxisEvent(axis, action, button, port)
                    }.toSet()

            current.minus(pressed).forEach {
                sendGamePadKey(event.device, it.keyCode, it.action, port, deviceBindings)
            }

            pressed = current
        }
    }

    /**
     * One button press, resolved and sent: per-game remap first, then the device binding, then the
     * key code as it arrived — the same order the key-event path uses. Separate from that path
     * because it carries no shortcut or menu handling: a trigger cannot be half of a shortcut
     * chord, since it never appears in `pressedKeys`.
     */
    private fun sendGamePadKey(
        device: InputDevice?,
        keyCode: Int,
        action: Int,
        port: Int,
        deviceBindings: Map<InputKey, RetroKey>,
    ) {
        val target = remapSession.targetFor(device, keyCode, deviceBindings)

        if (target != null && consumeRemapTarget(target, device, keyCode, action, port)) {
            return
        }

        val bindKeyCode =
            target?.let { RemapBridge.keyCodeFor(it) }
                ?: deviceBindings[InputKey(keyCode)]?.keyCode
                ?: keyCode

        retroGameView.retroGameView?.sendKeyEvent(action, bindKeyCode, port)
    }

    private suspend fun initializeGamePadMotionsFlow() {
        val events =
            combine(
                inputDeviceManager.getGamePadsPortMapperObservable(),
                motionEventsFlow,
                ::NTuple2,
            )

        events
            .safeCollect { (ports, event) ->
                ports(event.device)?.let {
                    sendStickMotions(event, it)
                }
            }
    }

    private suspend fun initializeControllersConfigFlow() {
        try {
            retroGameView.waitRetroGameViewInitialized()
            val controllers = controllerConfigsManager.getControllerConfigs(system.id, systemCoreConfig)
            controllerConfigsState.value = controllers
        } catch (e: Exception) {
            Timber.e(e)
        }
    }
}
