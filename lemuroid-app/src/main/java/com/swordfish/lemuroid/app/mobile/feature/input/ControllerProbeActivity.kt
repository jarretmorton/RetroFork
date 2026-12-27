package com.swordfish.lemuroid.app.mobile.feature.input

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppMessageHost
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.clipOnPadPadding
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.input.ProbeCapture
import com.swordfish.lemuroid.lib.input.ProbeDevice
import com.swordfish.lemuroid.lib.input.ProbeRecorder
import com.swordfish.lemuroid.lib.input.ProbeRow
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import timber.log.Timber
import java.io.File

/**
 * Reports exactly what a controller sends, so remapping can be built against observed facts
 * rather than what a pad is supposed to do.
 *
 * Events are intercepted at `dispatchKeyEvent`/`dispatchGenericMotionEvent` and consumed, which
 * is the only way to see keys the framework would otherwise spend on navigation — Back and Menu
 * in particular. That leaves no hardware way out of this screen, so Close is on screen and touch
 * is deliberately left alone.
 *
 * `KEYCODE_HOME` cannot be captured by any ordinary activity: the system consumes it before
 * dispatch. If the pad's Home button jumps to the launcher, that is the OS, and it is
 * unmappable — that observation is part of the probe, not a bug to work around.
 */
class ControllerProbeActivity : ComponentActivity() {
    private val recorder = ProbeRecorder()

    private val directoriesManager by lazy { DirectoriesManager(applicationContext) }

    /** Bumped on every capture so Compose re-reads the recorder, which is not itself observable. */
    private var revision by mutableStateOf(0)

    /**
     * When on, motion events are recorded but *not* consumed.
     *
     * This exists to answer one question: does Android synthesise `KEYCODE_DPAD_*` from this
     * pad's hat axes? The framework's `SyntheticInputStage` does that conversion — but only for
     * events the app leaves unhandled, and it runs *after* the stage that calls this activity.
     * So while the probe consumes motion (its normal, correct behaviour) the synthesis can never
     * fire, and a test for it would always come back negative regardless of the truth.
     *
     * Key events stay consumed either way, so Back still cannot leave the screen mid-run.
     */
    private var passMotionToSystem by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        noteConnectedDevices()

        setContent {
            AppTheme {
                // The Surface stops at the pad, and black fills what is left. Filling the whole
                // window with `surface` painted the covered strip in the theme's colour — near
                // enough to black in the dark theme to pass unnoticed, and cream in the light one.
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    Surface(modifier = Modifier.fillMaxSize().clipOnPadPadding()) {
                        ProbeScreen(
                            revision = revision,
                            rows = recorder.rowsNewestFirst(),
                            passMotionToSystem = passMotionToSystem,
                            onTogglePassMotion = { passMotionToSystem = it },
                            onSave = { saveCapture(share = false) },
                            onShare = { saveCapture(share = true) },
                            onClear = {
                                recorder.clear()
                                revision++
                            },
                            onClose = { finish() },
                        )
                    }
                    AppMessageHost(modifier = Modifier.align(Alignment.BottomCenter).clipOnPadPadding())
                }
            }
        }
    }

    /**
     * Records what is attached before anything is pressed, so a pad that presents several
     * `InputDevice`s is visible even if some of them never emit during the run.
     */
    private fun noteConnectedDevices() {
        // getDeviceIds() is an IntArray, which has map but not mapNotNull.
        InputDevice.getDeviceIds()
            .map { InputDevice.getDevice(it) }
            .filterNotNull()
            .forEach { recorder.noteDevice(it.toProbeDevice()) }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) {
            return true
        }

        val device = InputDevice.getDevice(event.deviceId)
        device?.let { recorder.noteDevice(it.toProbeDevice()) }

        val press =
            recorder.recordKey(
                deviceDescriptor = device?.descriptor ?: UNKNOWN_DESCRIPTOR,
                deviceName = device?.name ?: getString(R.string.probe_unknown_device),
                keyCode = event.keyCode,
                keyCodeName = KeyEvent.keyCodeToString(event.keyCode),
                scanCode = event.scanCode,
                repeatCount = event.repeatCount,
            )

        if (press != null) {
            Timber.i(
                "Probe key: %s (%d) scanCode=%d device=%s",
                press.keyCodeName,
                press.keyCode,
                press.scanCode,
                press.deviceDescriptor,
            )
            revision++
        }

        // Consumed unconditionally: a key that reaches the framework is a key the probe cannot
        // report on, and Back closing the screen mid-sequence is the most likely way to lose a run.
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val device = InputDevice.getDevice(event.deviceId) ?: return true
        recorder.noteDevice(device.toProbeDevice())

        var recordedAny = false

        device.motionRanges
            .filter { it.source and event.source != 0 }
            .forEach { range ->
                val move =
                    recorder.recordAxis(
                        deviceDescriptor = device.descriptor,
                        deviceName = device.name,
                        axis = range.axis,
                        axisName = MotionEvent.axisToString(range.axis),
                        value = event.getAxisValue(range.axis),
                    )

                if (move != null) {
                    Timber.i(
                        "Probe axis: %s %s (%.2f) device=%s",
                        move.axisName,
                        move.direction,
                        move.value,
                        move.deviceDescriptor,
                    )
                    recordedAny = true
                }
            }

        if (recordedAny) {
            revision++
        }

        return !passMotionToSystem
    }

    private fun saveCapture(share: Boolean) {
        val capture =
            recorder.build(
                app = BuildConfig.VERSION_NAME,
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                androidRelease = Build.VERSION.RELEASE,
            )

        val target = File(directoriesManager.getConfigsDirectory(), CAPTURE_FILE_NAME)

        val written =
            runCatching {
                target.parentFile?.mkdirs()
                target.writeText(ProbeCapture.toJson(capture))
                true
            }.onFailure {
                Timber.e(it, "Could not write the controller probe capture")
            }.getOrDefault(false)

        if (!written) {
            displayToast(R.string.probe_save_failed, Toast.LENGTH_LONG)
            return
        }

        Timber.i("Wrote controller probe capture to %s", target.absolutePath)

        if (share) {
            shareCapture(target)
        } else {
            displayToast(getString(R.string.probe_saved, target.absolutePath), Toast.LENGTH_LONG)
        }
    }

    private fun shareCapture(file: File) {
        val intent =
            runCatching {
                val uri =
                    FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "RetroFork controller probe")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.getOrElse {
                // Sharing the JSON as text still gets the capture into a session, which is the
                // only thing that matters here.
                Timber.w(it, "Could not share the capture as a file; falling back to text")
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, file.readText())
                }
            }

        startActivity(Intent.createChooser(intent, getString(R.string.probe_share)))
    }

    private fun InputDevice.toProbeDevice(): ProbeDevice =
        ProbeDevice(
            descriptor = descriptor,
            name = name,
            deviceId = id,
            vendorId = vendorId,
            productId = productId,
            sources = describeSources(sources),
            motionAxes = motionRanges.map { MotionEvent.axisToString(it.axis) }.distinct(),
        )

    companion object {
        const val CAPTURE_FILE_NAME = "taco-buttons.json"

        private const val UNKNOWN_DESCRIPTOR = "unknown"

        private val SOURCE_NAMES =
            mapOf(
                InputDevice.SOURCE_GAMEPAD to "gamepad",
                InputDevice.SOURCE_JOYSTICK to "joystick",
                InputDevice.SOURCE_DPAD to "dpad",
                InputDevice.SOURCE_KEYBOARD to "keyboard",
                InputDevice.SOURCE_TOUCHSCREEN to "touchscreen",
                InputDevice.SOURCE_MOUSE to "mouse",
                InputDevice.SOURCE_STYLUS to "stylus",
                InputDevice.SOURCE_TRACKBALL to "trackball",
            )

        fun describeSources(sources: Int): List<String> =
            SOURCE_NAMES
                .filter { (mask, _) -> sources and mask == mask }
                .map { it.value }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProbeScreen(
    revision: Int,
    rows: List<ProbeRow>,
    passMotionToSystem: Boolean,
    onTogglePassMotion: (Boolean) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    // safeDrawingPadding, not a plain padding: from Android 15 the system draws activities
    // edge-to-edge, so without this the title sits underneath the status bar clock.
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
    ) {
        // Everything except the buttons scrolls. With a clip-on pad attached there is roughly a
        // third of the screen left, and the instructions alone are taller than that — so the
        // toggle was cut mid-sentence and the captured presses, the entire point of the screen,
        // were off the bottom with no way to reach them.
        //
        // The actions stay pinned below rather than scrolling with the rest, because this activity
        // consumes every hardware key it can: Close is the only way out, and a way out that can be
        // scrolled off screen is not one.
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    text = stringResource(id = R.string.probe_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(id = R.string.probe_instructions),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Switch(checked = passMotionToSystem, onCheckedChange = onTogglePassMotion)
                    Text(
                        text = stringResource(id = R.string.probe_pass_motion),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Divider(modifier = Modifier.padding(top = 8.dp))
            }

            if (rows.isEmpty()) {
                item {
                    Text(
                        text = stringResource(id = R.string.probe_waiting),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                // revision is read so a capture on the (non-observable) recorder recomposes the list.
                item {
                    Text(
                        text = stringResource(R.string.probe_count, revision, rows.size),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                items(rows, key = { it.order }) { row ->
                    ProbeRowText(row)
                    Divider()
                }
            }
        }

        Divider()

        // FlowRow, not Row: four buttons do not fit one line on a phone, and a Row squeezes the
        // last one until its label wraps mid-word. One filled primary and three matching
        // outlined secondaries, rather than three different button styles.
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Close carries the filled emphasis, not Share. This screen swallows every hardware
            // key it can, so Close is the only way out of it — the one button a stranger to the
            // screen has to be able to find without reading the others.
            Button(onClick = onClose) {
                Text(text = stringResource(id = R.string.probe_close))
            }
            OutlinedButton(onClick = onShare) {
                Text(text = stringResource(id = R.string.probe_share))
            }
            OutlinedButton(onClick = onSave) {
                Text(text = stringResource(id = R.string.probe_save))
            }
            OutlinedButton(onClick = onClear) {
                Text(text = stringResource(id = R.string.probe_clear))
            }
        }
    }
}

@Composable
private fun ProbeRowText(row: ProbeRow) {
    val text =
        when (row) {
            is ProbeRow.Key ->
                with(row.press) {
                    "#$order  $keyCodeName ($keyCode)\n" +
                        "    scanCode $scanCode\n" +
                        "    $deviceName\n" +
                        "    $deviceDescriptor"
                }

            is ProbeRow.Axis ->
                with(row.move) {
                    "#$order  $axisName $direction (${"%.2f".format(value)})\n" +
                        "    $deviceName\n" +
                        "    $deviceDescriptor"
                }
        }

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
    )
}
