package com.swordfish.lemuroid.app.mobile.feature.settings.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.findActivity
import com.swordfish.lemuroid.app.shared.startup.RetroForkDiagnostics
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.diagnostics.DiagnosticsClipText
import com.swordfish.lemuroid.lib.diagnostics.StorageDiagnostics
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/**
 * The bug-report screen. With no adb, sharing this log into a Claude Code session is how
 * anything gets diagnosed — so Copy and Share matter more than the on-screen text.
 */
@Composable
fun DiagnosticsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var logTail by remember { mutableStateOf("Loading…") }
    var storageReport by remember { mutableStateOf("Loading…") }
    var controllerReport by remember { mutableStateOf("Loading…") }

    val directoriesManager = remember { DirectoriesManager(context.applicationContext) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            storageReport =
                runCatching { StorageDiagnostics.describe(directoriesManager) }
                    .getOrElse { "Could not read storage: ${it.message}" }

            controllerReport =
                runCatching { ControllerDiagnostics.describe() }
                    .getOrElse { "Could not read controllers: ${it.message}" }

            val logger = RetroForkDiagnostics.logger
            logger?.flush()
            logTail = logger?.readTail() ?: "The file logger did not start; there is nothing to show."
        }
    }

    LemuroidSettingsPage(
        modifier = modifier,
        title = stringResource(id = R.string.settings_title_diagnostics),
        onBack = onBack,
    ) {
        LemuroidCardSettingsGroup {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            id = R.string.diagnostics_summary,
                            BuildConfig.VERSION_NAME,
                            directoriesManager.getLogsDirectory().absolutePath,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(onClick = { shareLog(context, directoriesManager) }) {
                        Text(text = stringResource(id = R.string.diagnostics_share))
                    }
                    OutlinedButton(onClick = { copyLog(context, "$storageReport\n\n$logTail") }) {
                        Text(text = stringResource(id = R.string.diagnostics_copy))
                    }
                }

                // Where the data actually is. The legacy directories live under
                // Android/data/, which the Files app cannot browse, so this is the only way
                // to see them without plugging the phone into a computer.
                Text(
                    text = stringResource(id = R.string.diagnostics_storage_heading),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = storageReport,
                    style = MaterialTheme.typography.bodySmall,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )

                Text(
                    text = stringResource(id = R.string.diagnostics_controllers_heading),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = controllerReport,
                    style = MaterialTheme.typography.bodySmall,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )

                Text(
                    text = stringResource(id = R.string.diagnostics_log_heading),
                    style = MaterialTheme.typography.titleSmall,
                )

                // Monospaced-ish dump. Horizontal scroll keeps long stack traces readable
                // instead of wrapping them into soup.
                Text(
                    text = logTail,
                    style = MaterialTheme.typography.bodySmall,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}

/**
 * Copies as much of the report as the clipboard will reliably carry, and always says what
 * happened. Silence here is the worst outcome: a dropped clip leaves the *previous* clip in
 * place, so the paste looks fine while carrying stale text.
 */
private fun copyLog(
    context: Context,
    text: String,
) {
    val clip = DiagnosticsClipText.forClipboard(text)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    val copied =
        runCatching {
            checkNotNull(clipboard).setPrimaryClip(ClipData.newPlainText("RetroFork log", clip.text))
            true
        }.onFailure {
            Timber.w(it, "Could not put the diagnostics report on the clipboard")
        }.getOrDefault(false)

    val message =
        when {
            !copied -> context.getString(R.string.diagnostics_copy_failed)
            clip.trimmed -> context.getString(R.string.diagnostics_copy_trimmed)
            else ->
                context.getString(
                    R.string.diagnostics_copied,
                    Formatter.formatShortFileSize(context, clip.text.length.toLong()),
                )
        }

    context.findActivity()?.displayToast(message, Toast.LENGTH_LONG)
}

/**
 * Shares the log file itself rather than its text, so crash files and a full log survive the
 * trip intact. Falls back to sharing the visible tail as plain text if the file cannot be
 * exposed — better a partial report than none.
 */
private fun shareLog(
    context: Context,
    directoriesManager: DirectoriesManager,
) {
    val logger = RetroForkDiagnostics.logger
    logger?.flush()

    val logFile = logger?.logFile() ?: File(directoriesManager.getLogsDirectory(), "retrofork.log")

    val shareIntent =
        runCatching {
            val uri =
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    logFile,
                )
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "RetroFork log (build ${BuildConfig.VERSION_NAME})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrElse {
            Timber.w(it, "Could not share the log file; falling back to plain text")
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, logger?.readTail() ?: "No log available.")
            }
        }

    context.startActivity(
        Intent.createChooser(shareIntent, context.getString(R.string.diagnostics_share)),
    )
}
