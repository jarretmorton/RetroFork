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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
 * **Derived, never accumulated.** What is reserved right now is a pure function of two pieces of
 * state — whether a pad is attached, and what the slider was last dragged to — recomputed on every
 * read. The version before this one instead *wrote* the inset on each attach and detach, which
 * meant a missed or mis-ordered event left a number nobody would ever correct: the pad came off and
 * the app stayed shrunk until it was restarted. There is nothing to miss now. If the hardware says
 * no pad, the answer is zero, however many events it took to notice.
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
     * What the hardware says, re-read from scratch on every input-device event rather than nudged
     * by one. Shared across the process so every screen agrees.
     */
    private val attachedState = mutableStateOf(anyClipOnPadAttached())

    /**
     * What the slider was last dragged to, and whether a pad was attached when it was.
     *
     * Recording the attachment alongside the number is what lets the inset be adjusted with no pad
     * present — the point being that you cannot judge how much of the screen a controller hides
     * while holding the controller over that part of the screen. The override applies only while
     * the hardware still matches; the moment a pad clips on or comes off it stops counting, and the
     * answer falls back to what the hardware implies. No event has to arrive for that to happen.
     */
    private val overrideState = mutableStateOf<Override?>(null)

    private data class Override(val attached: Boolean, val dp: Int)

    internal val attached: State<Boolean>
        get() = attachedState

    internal fun refreshAttached() {
        attachedState.value = anyClipOnPadAttached()
    }

    /** What to reserve right now. Reads snapshot state, so callers recompose when it moves. */
    internal fun liveDp(context: Context): Int {
        val isAttached = attachedState.value
        val override = overrideState.value

        if (override != null && override.attached == isAttached) {
            return override.dp
        }

        return if (isAttached) preset(context) else 0
    }

    internal fun setLiveDp(
        context: Context,
        dp: Int,
    ) {
        overrideState.value = Override(attachedState.value, dp)
        storePreset(context, dp)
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
    private fun storePreset(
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
 * Keeps [ClipOnPadInset]'s idea of the hardware current.
 *
 * Three chances to notice, because being wrong here is what strands the app at the wrong size:
 * every input-device event, every time the app comes back to the foreground, and once the moment
 * this is registered. The last two exist because a pad can be unclipped while the app is in the
 * background, where there may be no composition left holding a listener.
 *
 * Called from several places at once; the listeners are independent and all say the same thing.
 */
@Composable
private fun ClipOnPadAttachmentWatcher() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(context, lifecycleOwner) {
        val inputManager = context.getSystemService(InputManager::class.java)

        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    ClipOnPadInset.refreshAttached()
                }

                override fun onInputDeviceChanged(deviceId: Int) {
                    ClipOnPadInset.refreshAttached()
                }

                override fun onInputDeviceRemoved(deviceId: Int) {
                    ClipOnPadInset.refreshAttached()
                }
            }

        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    ClipOnPadInset.refreshAttached()
                }
            }

        inputManager?.registerInputDeviceListener(listener, null)
        lifecycleOwner.lifecycle.addObserver(observer)
        ClipOnPadInset.refreshAttached()

        onDispose {
            inputManager?.unregisterInputDeviceListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

/**
 * The inset to reserve right now: the live value in portrait, zero in landscape.
 */
@Composable
fun rememberClipOnPadInset(): State<Dp> {
    val context = LocalContext.current
    ClipOnPadAttachmentWatcher()

    val isPortrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE

    return remember(context, isPortrait) {
        derivedStateOf {
            if (isPortrait) ClipOnPadInset.liveDp(context).dp else 0.dp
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
    ClipOnPadAttachmentWatcher()
    return remember(context) { LiveInsetState(context) }
}

/** A window onto [ClipOnPadInset], not a copy of it — there is no value of its own to go stale. */
private class LiveInsetState(private val context: Context) : MutableState<Int> {
    override var value: Int
        get() = ClipOnPadInset.liveDp(context)
        set(value) {
            ClipOnPadInset.setLiveDp(context, value)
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
 * preference to match the hardware they are literally holding would be absurd.
 */
@Composable
fun rememberClipOnPadAttached(): State<Boolean> {
    ClipOnPadAttachmentWatcher()
    return ClipOnPadInset.attached
}

private fun anyClipOnPadAttached(): Boolean =
    runCatching {
        InputDevice.getDeviceIds()
            .map { InputDevice.getDevice(it) }
            .filterNotNull()
            .any { ClipOnPads.isClipOn(it.vendorId, it.productId) }
    }.getOrDefault(false)
