package com.swordfish.lemuroid.app.mobile.feature.gamemenu.controls

import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ConfirmResetDialog
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.remap.GlobalRemap
import com.swordfish.lemuroid.app.shared.input.remap.RemapBridge
import com.swordfish.lemuroid.lib.input.remap.DeviceRemap
import com.swordfish.lemuroid.lib.input.remap.GameRemapConfig
import com.swordfish.lemuroid.lib.input.remap.RemapStore
import com.swordfish.lemuroid.lib.input.remap.RemapTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Per-game controls, edited from inside the game menu with the pad in hand.
 *
 * Press-to-assign rather than pick-from-a-list: the controller is already being held, and asking
 * which physical button someone means is exactly the question a press answers unambiguously. It
 * also sidesteps having to name buttons, which is where a pad's printed labels and its key codes
 * can disagree.
 *
 * Writes straight to `Emulation/configs/`, so the file is the source of truth and a hand edit is
 * equivalent to anything done here.
 */
@Composable
fun GameMenuControlsScreen(
    systemId: String,
    gameFileName: String,
    store: RemapStore,
    deviceDefaults: Map<InputKey, RetroKey>,
    requestKeyCapture: ((KeyEvent) -> Unit) -> Unit,
    cancelKeyCapture: () -> Unit,
) {
    // Kept alongside the config so a refused file can say so. Without this, a config this build
    // will not touch looks exactly like no config at all — every row would read as unassigned and
    // the first edit would overwrite a file the user believed was in force.
    var loaded by remember { mutableStateOf(store.loadDetailed(systemId, gameFileName)) }
    var config by remember {
        mutableStateOf((loaded as? GameRemapConfig.ParseResult.Success)?.config ?: GameRemapConfig())
    }
    var awaiting by remember { mutableStateOf<RemapTarget?>(null) }
    var showCopyPicker by remember { mutableStateOf(false) }
    var askBeforeReset by remember { mutableStateOf(false) }

    // Whichever pad is attached. Bindings are keyed by descriptor, which survives reconnects
    // where the numeric device id does not.
    val descriptor = remember { connectedGamePadDescriptor() }

    // The values these switches inherit when the game says nothing. Read once: this menu is built
    // fresh every time it opens, and gamepad settings cannot be reached from inside it.
    val context = LocalContext.current
    val globals = remember(context) { GlobalRemap.read(context) }

    // The device-wide bindings this game's config sits on top of, global swaps already folded in
    // by InputDeviceManager — so a row here shows what the button actually does right now, and the
    // dot marks only what *this game* changed.
    //
    // Showing overrides alone made every row read as unassigned, which is how four correct
    // bindings once produced four invisible outcomes: with no baseline on screen there was no way
    // to tell a real edit from a no-op.
    val defaultTargets =
        remember(deviceDefaults) {
            deviceDefaults.entries.mapNotNull { (inputKey, retroKey) ->
                RemapBridge.targetForKeyCode(retroKey.keyCode)?.let { inputKey.keyCode to it }
            }.toMap()
        }

    fun persist(updated: GameRemapConfig) {
        config = updated
        loaded = GameRemapConfig.ParseResult.Success(updated)
        store.save(systemId, gameFileName, updated)
    }

    fun bind(
        target: RemapTarget,
        event: KeyEvent,
    ) {
        val key = KeyEvent.keyCodeToString(event.keyCode)
        val deviceKey = event.device?.descriptor ?: descriptor ?: return
        val existing = config.devices[deviceKey] ?: DeviceRemap()

        // One physical button drives one target, so assigning it here removes it from wherever
        // it was. Leaving both would make the button fire two things at once.
        val bindings =
            existing.bindings
                .filterValues { it != target.name }
                .plus(key to target.name)

        persist(config.copy(devices = config.devices + (deviceKey to existing.copy(bindings = bindings))))
    }

    // Outside the list, deliberately. It used to live inside the header item, and once Copy moved
    // to the foot of the page that item was scrolled away — and therefore disposed — by the time
    // the button was reachable, so the dialog often simply never appeared.
    //
    // The listing walks the configs tree, so it runs off the main thread and starts empty rather
    // than blocking the frame that opens the dialog.
    var copySources by remember { mutableStateOf(emptyList<RemapStore.ConfiguredGame>()) }

    LaunchedEffect(showCopyPicker) {
        if (showCopyPicker) {
            copySources =
                withContext(Dispatchers.IO) {
                    // Excludes this game: copying a config onto itself is a no-op that looks like a bug.
                    store.listConfigured()
                        .filterNot { it.systemId == systemId && it.gameFileName == gameFileName }
                }
        }
    }

    if (showCopyPicker) {
        CopyFromDialog(
            sources = copySources,
            onDismiss = { showCopyPicker = false },
            onPick = { source ->
                showCopyPicker = false
                if (store.copy(source.systemId, source.gameFileName, systemId, gameFileName)) {
                    config = store.load(systemId, gameFileName) ?: GameRemapConfig()
                }
            },
        )
    }

    if (askBeforeReset) {
        ConfirmResetDialog(
            title = stringResource(R.string.game_controls_reset_question),
            paragraphs = listOf(stringResource(R.string.game_controls_reset_clears, gameFileName)),
            onConfirm = {
                store.delete(systemId, gameFileName)
                config = GameRemapConfig()
            },
            onDismiss = { askBeforeReset = false },
        )
    }

    // One LazyColumn for the whole screen. The header and the swaps used to sit in a fixed Column
    // above it, so once the swaps were added there was more content than height and the top of the
    // page could not be reached.
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item {
            Text(
                text = stringResource(R.string.game_menu_controls_summary),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(16.dp),
            )

            val warning =
                when (val result = loaded) {
                    is GameRemapConfig.ParseResult.TooNew ->
                        stringResource(
                            R.string.game_menu_controls_config_too_new,
                            result.version,
                            GameRemapConfig.VERSION,
                        )

                    GameRemapConfig.ParseResult.Malformed ->
                        stringResource(R.string.game_menu_controls_config_unreadable)

                    else -> null
                }

            if (warning != null) {
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        item {
            Divider()
            QuickSwaps(
                config = config,
                descriptor = descriptor,
                globals = globals,
                onChange = { persist(it) },
            )
            Divider()
        }

        items(ASSIGNABLE_TARGETS, key = { it.name }) { target ->
            val overrides =
                descriptor
                    ?.let { config.devices[it] }
                    ?.bindings
                    ?.mapNotNull { (keyName, targetName) ->
                        RemapBridge.keyCodeFromName(keyName)?.let { it to targetName }
                    }
                    ?.toMap()
                    .orEmpty()

            val effective = defaultTargets + overrides.mapValues { RemapTarget.parse(it.value) }

            val boundKeys =
                effective
                    .filterValues { it == target }
                    .keys
                    .joinToString { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_BUTTON_") }

            TargetRow(
                label = target.name,
                bound = boundKeys,
                isOverridden = overrides.values.any { it == target.name },
                isAwaiting = awaiting == target,
                onClick = {
                    awaiting = target
                    requestKeyCapture { event ->
                        bind(target, event)
                        awaiting = null
                    }
                },
            )
            Divider()
        }

        // Reset and Copy sit under the assignments they act on, not above them. Reset drops the
        // whole config, so the swaps at the top go back to following the global settings along
        // with everything else — which is what the same button does on the device-wide page.
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = {
                    cancelKeyCapture()
                    awaiting = null
                    askBeforeReset = true
                }) {
                    Text(stringResource(R.string.game_menu_controls_reset))
                }

                TextButton(onClick = {
                    cancelKeyCapture()
                    awaiting = null
                    showCopyPicker = true
                }) {
                    Text(stringResource(R.string.game_menu_controls_copy))
                }

                if (awaiting != null) {
                    TextButton(onClick = {
                        cancelKeyCapture()
                        awaiting = null
                    }) {
                        Text(stringResource(R.string.game_menu_controls_cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyFromDialog(
    sources: List<RemapStore.ConfiguredGame>,
    onDismiss: () -> Unit,
    onPick: (RemapStore.ConfiguredGame) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.game_menu_controls_cancel))
            }
        },
        title = { Text(stringResource(R.string.game_menu_controls_copy)) },
        text = {
            if (sources.isEmpty()) {
                Text(stringResource(R.string.game_menu_controls_copy_empty))
            } else {
                LazyColumn {
                    items(sources, key = { it.systemId + "/" + it.gameFileName }) { source ->
                        Text(
                            text = source.systemId + " · " + source.gameFileName,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(source) }
                                    .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun TargetRow(
    label: String,
    bound: String,
    isOverridden: Boolean,
    isAwaiting: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text =
                when {
                    isAwaiting -> stringResource(R.string.game_menu_controls_press_a_button)
                    bound.isEmpty() -> stringResource(R.string.game_menu_controls_unassigned)
                    // A dot marks a per-game override, so a row showing the default is visibly
                    // different from one this config actually changed.
                    isOverridden -> "• $bound"
                    else -> bound
                },
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * `UNBOUND` is excluded: it is what the config stores for a deliberately dead button, not
 * something a user assigns a key to.
 */
private val ASSIGNABLE_TARGETS: List<RemapTarget> =
    RemapTarget.entries.filter { it != RemapTarget.UNBOUND }

private fun connectedGamePadDescriptor(): String? =
    InputDevice.getDeviceIds()
        .map { InputDevice.getDevice(it) }
        .filterNotNull()
        .firstOrNull { it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD }
        ?.descriptor

/**
 * The handful of rearrangements that press-to-assign cannot express.
 *
 * **The D-pad rows are not a convenience, they are the only route.** On a pad like the Pocket Taco
 * the D-pad is a HAT *axis*, not a set of keycodes, and in a game this app consumes motion events
 * itself — so the framework never synthesises `KEYCODE_DPAD_*` and there is no key for the capture
 * screen to catch. Binding the D-pad to an analog target by pressing it can never work; it has to
 * be a flag on the game.
 *
 * The shoulder swaps are ordinary bindings underneath, written as a pair, so they show up in the
 * list below like anything else. One mechanism, two ways in.
 *
 * **All four inherit from the global settings and store only disagreement.** A switch that matches
 * the global value writes nothing into the game's config, so Reset here returns the game to the
 * global answer rather than to bare identity — and turning a global switch off later undoes it
 * everywhere at once, because no game ever recorded it. Only a game that deliberately differs from
 * global carries anything, and that survives, which is exactly the split worth keeping.
 */
@Composable
private fun QuickSwaps(
    config: GameRemapConfig,
    descriptor: String?,
    globals: GlobalRemap,
    onChange: (GameRemapConfig) -> Unit,
) {
    fun swapped(
        pair: SwapPair,
        globalOn: Boolean,
    ): Boolean {
        val bindings = descriptor?.let { config.devices[it] }?.bindings
        val first = bindings?.get(pair.firstKey)
        val second = bindings?.get(pair.secondKey)

        return when {
            first == pair.secondTarget && second == pair.firstTarget -> true
            // Written the identity way round on purpose: that is how a game says "not swapped"
            // while global says it is. Absence would mean inherit, which is the opposite.
            first == pair.firstTarget && second == pair.secondTarget -> false
            else -> globalOn
        }
    }

    fun setSwapped(
        pair: SwapPair,
        globalOn: Boolean,
        on: Boolean,
    ) {
        val device = descriptor ?: return
        val existing = config.devices[device] ?: DeviceRemap()
        val bindings =
            when {
                on == globalOn -> existing.bindings - pair.firstKey - pair.secondKey
                on ->
                    existing.bindings +
                        (pair.firstKey to pair.secondTarget) +
                        (pair.secondKey to pair.firstTarget)
                else ->
                    existing.bindings +
                        (pair.firstKey to pair.firstTarget) +
                        (pair.secondKey to pair.secondTarget)
            }
        onChange(config.copy(devices = config.devices + (device to existing.copy(bindings = bindings))))
    }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = stringResource(R.string.game_menu_controls_swaps),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
        )

        SwapRow(
            label = stringResource(R.string.game_menu_controls_dpad_left_stick),
            checked = config.dpadDrivesLeftStick ?: globals.dpadDrivesLeftStick,
            onChange = { on ->
                onChange(config.copy(dpadDrivesLeftStick = on.takeIf { it != globals.dpadDrivesLeftStick }))
            },
        )
        SwapRow(
            label = stringResource(R.string.game_menu_controls_dpad_right_stick),
            checked = config.dpadDrivesRightStick ?: globals.dpadDrivesRightStick,
            onChange = { on ->
                onChange(config.copy(dpadDrivesRightStick = on.takeIf { it != globals.dpadDrivesRightStick }))
            },
        )
        SwapRow(
            label = stringResource(R.string.game_menu_controls_swap_l),
            enabled = descriptor != null,
            checked = swapped(SHOULDER_L, globals.swapShoulderL),
            onChange = { setSwapped(SHOULDER_L, globals.swapShoulderL, it) },
        )
        SwapRow(
            label = stringResource(R.string.game_menu_controls_swap_r),
            enabled = descriptor != null,
            checked = swapped(SHOULDER_R, globals.swapShoulderR),
            onChange = { setSwapped(SHOULDER_R, globals.swapShoulderR, it) },
        )
    }
}

@Composable
private fun SwapRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

/**
 * A pair of buttons to exchange.
 *
 * Both halves carry a [RemapTarget] name, because bindings map a key code to a *target* — never to
 * another key code. Writing `KEYCODE_BUTTON_L2` on the right-hand side produced a value
 * `RemapTarget.parse` could not read, and the resolver dropped it without a word, which is why the
 * first version of this toggle appeared to do nothing at all.
 */
private data class SwapPair(
    val firstKey: String,
    val firstTarget: String,
    val secondKey: String,
    val secondTarget: String,
)

/** Note the target names: the shoulder buttons are `RETRO_L`/`RETRO_R`, not `RETRO_L1`. */
private val SHOULDER_L = SwapPair("KEYCODE_BUTTON_L1", "RETRO_L", "KEYCODE_BUTTON_L2", "RETRO_L2")
private val SHOULDER_R = SwapPair("KEYCODE_BUTTON_R1", "RETRO_R", "KEYCODE_BUTTON_R2", "RETRO_R2")
