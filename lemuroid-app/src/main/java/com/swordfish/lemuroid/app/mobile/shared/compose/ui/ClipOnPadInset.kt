package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.input.remap.ClipOnPads
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How much of the bottom of the screen a clipped-on controller is covering.
 *
 * **One number for the whole app.** The occlusion is a property of the controller and the phone,
 * not of any particular game or screen, so the library, the settings pages, the in-game menu and
 * the picture itself all read this.
 *
 * An earlier version derived the gameplay rectangle from the touch controls instead. That was
 * measuring a proxy: the touch pads are sized by a comfort slider for thumbs, so making the
 * on-screen buttons bigger would have shrunk the picture behind a pad that had not moved.
 *
 * Portrait only. The pad clips to what is the bottom edge in portrait; rotate the phone and that
 * edge becomes a side, where a bottom inset would help nothing.
 *
 * **Two numbers, not one.** The *preset* is the last non-zero value the slider was left at, and is
 * what a pad is worth; the *live* value is what is reserved at this moment. They are separate
 * because the setting has to be adjustable with no pad attached — otherwise the only way to see the
 * inset move is to be holding the thing that makes the bottom of the screen hard to touch. So the
 * live value is free to be dragged anywhere while the app is running, and the hardware overrules it
 * at exactly two moments: a pad appears, and it is worth the preset; a pad goes away — or was never
 * there when the process started — and it is worth nothing.
 */
object ClipOnPadInset {
    /**
     * Measured by eye on the Pocket Taco. Was 250 until the dead strips below the content and the
     * navigation bar were removed — the app now ends where the number says it does, so the number
     * had to grow by roughly what those strips were adding.
     */
    const val DEFAULT_DP = 300

    /**
     * Coarse enough to drive with a thumb or a D-pad, fine enough to tune by eye — and a divisor
     * of [DEFAULT_DP], so the default sits exactly on the grid rather than between two stops.
     */
    const val STEP_DP = 10

    /**
     * The live value, shared by everything in this process.
     *
     * A plain global rather than a preference. A preference would be seen by the game process too,
     * and the two processes disagree about the hardware whenever one of them is not in the
     * foreground — they would take turns resetting each other's value. Each process resolving its
     * own from the pad it can actually see is both simpler and right.
     */
    private var liveState: MutableState<Int>? = null

    /** What the hardware last said, so that only a *change* in it moves the live value. */
    private var lastAttached: Boolean = false

    @Synchronized
    internal fun live(context: Context): MutableState<Int> {
        liveState?.let { return it }

        val attached = anyClipOnPadAttached()
        lastAttached = attached
        return mutableStateOf(if (attached) preset(context) else 0)
            .also { liveState = it }
    }

    /**
     * Called on every input-device event. Writes the live value only when attachment actually
     * flipped — a bare "set it from the hardware" here would undo the slider on any unrelated
     * device event, which is most of them.
     */
    @Synchronized
    internal fun onAttachmentChanged(
        context: Context,
        attached: Boolean,
    ) {
        if (attached == lastAttached) {
            return
        }
        lastAttached = attached
        liveState?.value = if (attached) preset(context) else 0
    }

    internal fun preset(context: Context): Int =
        SharedPreferencesHelper
            .getSharedPreferences(context)
            .getInt(context.getString(R.string.pref_key_clip_on_inset), DEFAULT_DP)

    /**
     * Remembers a value as what a pad is worth — **unless it is zero**.
     *
     * Zero is the state of having no pad, not an opinion about one. Dragging the slider down to
     * the bottom is how you look at the full screen; it is not a claim that the controller covers
     * nothing. Letting a zero through would erase the number the moment it was tested against, and
     * connecting the pad afterwards would reserve nothing at all.
     */
    internal fun storePreset(
        context: Context,
        dp: Int,
    ) {
        if (dp == 0) {
            return
        }
        SharedPreferencesHelper
            .getSharedPreferences(context)
            .edit { putInt(context.getString(R.string.pref_key_clip_on_inset), dp) }
    }

    /**
     * The ceiling: half the screen, to the nearest stop. Reserving more than half would leave the
     * picture smaller than the pad hiding it, which no pad is worth.
     */
    fun maxDp(screenHeightDp: Int): Int =
        ((screenHeightDp / 2f / STEP_DP).roundToInt() * STEP_DP).coerceAtLeast(STEP_DP)

    /** The nearest stop. Idempotent, so a value never drifts by being set twice. */
    fun snap(
        dp: Int,
        maxDp: Int,
    ): Int = ((dp.toFloat() / STEP_DP).roundToInt() * STEP_DP).coerceIn(0, maxDp)

    /**
     * Intervals between the slider's endpoints. Material's `steps` counts the stops *between* the
     * ends, so this is one less than the number of intervals — getting that wrong is what made the
     * slider land on different values going up and coming down: with 41 intervals across 320dp the
     * stops fell every 7.8dp, none of them whole numbers, and truncation then rounded each one
     * differently depending on which side it was approached from.
     */
    fun sliderSteps(maxDp: Int): Int = (maxDp / STEP_DP - 1).coerceAtLeast(0)
}

/**
 * The inset to reserve right now: the live value in portrait, zero in landscape.
 */
@Composable
fun rememberClipOnPadInset(): State<Dp> {
    val context = LocalContext.current

    // Not for its value — for its listener, which is what notices a pad arriving or leaving. Any
    // screen that reserves the inset is a screen that has to see the pad change.
    rememberClipOnPadAttached()

    val live = remember(context) { ClipOnPadInset.live(context) }
    val isPortrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE

    return remember(live, isPortrait) {
        derivedStateOf {
            if (isPortrait) live.value.dp else 0.dp
        }
    }
}

/**
 * Bottom padding that lifts something out from behind a clip-on pad.
 *
 * For dialogs, sheets and the activities that open on top of the app — none of which are inside the
 * scaffold, so none of which inherit its padding. A dialog is centred in its window, so padding
 * equal to the inset moves it up by half of that, which is exactly the distance between the centre
 * of the screen and the centre of what is left of it.
 */
@Composable
fun Modifier.clipOnPadPadding(): Modifier = this.padding(bottom = rememberClipOnPadInset().value)

/**
 * The live inset, for the one control that sets it.
 *
 * Reading gives what is reserved right now; writing moves it, and records it as the preset if it
 * is not zero — so whatever was dialled in with no pad attached is what the pad is worth the next
 * time it clips on, and dragging all the way down to look at the full screen costs nothing.
 */
@Composable
fun rememberClipOnPadInsetLive(): MutableState<Int> {
    val context = LocalContext.current
    rememberClipOnPadAttached()
    return remember(context) { LiveInsetState(context, ClipOnPadInset.live(context)) }
}

/** Moves the live value, and remembers it as the preset. */
private class LiveInsetState(
    private val context: Context,
    private val backing: MutableState<Int>,
) : MutableState<Int> by backing {
    override var value: Int
        get() = backing.value
        set(value) {
            backing.value = value
            ClipOnPadInset.storePreset(context, value)
        }

    override fun component1(): Int = value

    override fun component2(): (Int) -> Unit = { value = it }
}

/** Half the screen, to the nearest stop — the most the inset is allowed to be. */
@Composable
fun rememberClipOnPadInsetMax(): Int {
    val configuration = LocalConfiguration.current

    // The long edge, not the current height: the inset only ever applies in portrait, and the
    // ceiling should not halve itself because the settings page happened to be read sideways.
    val portraitHeightDp = max(configuration.screenHeightDp, configuration.screenWidthDp)

    return remember(portraitHeightDp) { ClipOnPadInset.maxDp(portraitHeightDp) }
}

/**
 * Holds the app upright while a clip-on pad is attached.
 *
 * A clip-on controller grips what is the bottom edge in portrait. Rotate the phone and the pad is
 * along a side, held sideways, with the thumbsticks facing the wrong way — there is no way to use
 * one in landscape, so auto-rotate can only ever get it wrong. Releasing the lock when the pad
 * comes off returns the app to whatever the system wants, rather than leaving it stuck.
 *
 * Deliberately scoped to *clip-on* pads rather than to any gamepad. A controller you hold
 * separately has no opinion about which way the phone is, and landscape is often the better way to
 * play with one.
 *
 * Lives in [AppTheme], which every mobile activity wraps in, so the library, the game, the menu
 * and the dialogs all obey it without each remembering to.
 */
@Composable
fun ClipOnPadPortraitLock() {
    val attached = rememberClipOnPadAttached().value
    val activity = LocalContext.current.findActivity()

    LaunchedEffect(activity, attached) {
        // Plain PORTRAIT rather than USER_PORTRAIT: reverse portrait would put the pad at the top
        // of the screen, which is no more usable than landscape.
        activity?.requestedOrientation =
            if (attached) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
    }
}

/**
 * Whether a controller that physically covers the bottom of the screen is attached.
 *
 * Reactive rather than a setting: the pad clips on and off, and asking the user to toggle a
 * preference to match the hardware they are literally holding would be absurd. Uses the same
 * `InputManager` listener the rest of the input stack already relies on.
 */
@Composable
fun rememberClipOnPadAttached(): State<Boolean> {
    val context = LocalContext.current
    val attached = remember { mutableStateOf(anyClipOnPadAttached()) }

    DisposableEffect(context) {
        val inputManager = context.getSystemService(InputManager::class.java)

        fun refresh() {
            val now = anyClipOnPadAttached()
            attached.value = now
            ClipOnPadInset.onAttachmentChanged(context, now)
        }

        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    refresh()
                }

                override fun onInputDeviceChanged(deviceId: Int) {
                    refresh()
                }

                override fun onInputDeviceRemoved(deviceId: Int) {
                    refresh()
                }
            }

        inputManager?.registerInputDeviceListener(listener, null)
        onDispose { inputManager?.unregisterInputDeviceListener(listener) }
    }

    return attached
}

private fun anyClipOnPadAttached(): Boolean =
    runCatching {
        InputDevice.getDeviceIds()
            .map { InputDevice.getDevice(it) }
            .filterNotNull()
            .any { ClipOnPads.isClipOn(it.vendorId, it.productId) }
    }.getOrDefault(false)
