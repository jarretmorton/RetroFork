package com.swordfish.lemuroid.lib.diagnostics

import android.os.Build
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes an uncaught exception to `Emulation/logs/crash-<timestamp>.txt` before the process
 * dies, then hands off to whatever handler was already installed so the app still behaves
 * normally (dialog, process death).
 *
 * The point is that the file survives in a directory the Files app can see: when the app
 * crashes on launch and there is no adb, this is the only way the stack trace reaches a
 * session. The build number is included because the first question about any crash report is
 * always "which build?".
 */
class RetroForkCrashHandler(
    private val directoriesManager: DirectoriesManager,
    private val buildNumber: String,
    private val logger: RetroForkLogger?,
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(
        thread: Thread,
        error: Throwable,
    ) {
        // Anything failing in here must not stop the default handler from running.
        runCatching { writeCrashFile(thread, error) }
        runCatching { logger?.flush() }
        previous?.uncaughtException(thread, error)
    }

    private fun writeCrashFile(
        thread: Thread,
        error: Throwable,
    ) {
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(directoriesManager.getLogsDirectory(), "crash-$timestamp.txt")

        val stackTrace =
            StringWriter().also { writer ->
                PrintWriter(writer).use { error.printStackTrace(it) }
            }.toString()

        file.writeText(
            buildString {
                appendLine("RetroFork crash")
                appendLine("build:     $buildNumber")
                appendLine("timestamp: $timestamp")
                appendLine("thread:    ${thread.name}")
                appendLine("device:    ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("android:   API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                appendLine()
                append(stackTrace)
            },
        )
    }

    companion object {
        fun install(
            directoriesManager: DirectoriesManager,
            buildNumber: String,
            logger: RetroForkLogger?,
        ) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler(
                RetroForkCrashHandler(directoriesManager, buildNumber, logger, previous),
            )
        }
    }
}
