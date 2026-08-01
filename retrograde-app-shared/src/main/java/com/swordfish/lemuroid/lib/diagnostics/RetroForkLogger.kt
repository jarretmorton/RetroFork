package com.swordfish.lemuroid.lib.diagnostics

import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * There is no adb in this project — the phone is the only test device and it is never plugged
 * into anything. This is the replacement: a rotating log file in the user-visible tree at
 * `Emulation/logs/retrofork.log`, which the human can read or share straight from the Files app
 * even when the app will not start.
 *
 * Installed as a [Timber.Tree], so every existing `Timber` call across every module lands here
 * with no call-site changes.
 *
 * Writes happen on a single background thread: logging is called from the emulator's hot paths
 * and must never block them, and serialising through one thread keeps lines from interleaving.
 */
class RetroForkLogger(
    private val directoriesManager: DirectoriesManager,
    private val buildNumber: String,
) : Timber.Tree() {
    private val executor = Executors.newSingleThreadExecutor { task -> Thread(task, "retrofork-log") }

    private val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun start() {
        Timber.plant(this)
        write("---- RetroFork build $buildNumber — log opened ----")
    }

    /** Newest lines last. Used by the in-app Diagnostics screen. */
    fun readTail(maxLines: Int = TAIL_LINES): String {
        val file = logFile()
        if (!file.exists()) {
            return "No log yet."
        }
        return runCatching {
            file.readLines().takeLast(maxLines).joinToString("\n")
        }.getOrElse { "Could not read the log: ${it.message}" }
    }

    fun logFile(): File = File(directoriesManager.getLogsDirectory(), LOG_FILE_NAME)

    /**
     * Blocks until everything queued has hit disk. Call before sharing the log, otherwise the
     * most interesting lines — the ones just written — may still be sitting in the queue.
     */
    fun flush() {
        runCatching {
            executor.submit { }.get(FLUSH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        }
    }

    override fun log(
        priority: Int,
        tag: String?,
        message: String,
        t: Throwable?,
    ) {
        val level =
            when (priority) {
                android.util.Log.VERBOSE -> "V"
                android.util.Log.DEBUG -> "D"
                android.util.Log.INFO -> "I"
                android.util.Log.WARN -> "W"
                android.util.Log.ERROR -> "E"
                else -> "?"
            }

        val stackTrace = t?.let { "\n${it.stackTraceToString()}" } ?: ""
        write("$level/${tag ?: "RetroFork"}: $message$stackTrace")
    }

    private fun write(line: String) {
        val timestamp = synchronized(timestampFormat) { timestampFormat.format(Date()) }
        executor.execute {
            runCatching {
                val file = logFile()
                rotateIfNeeded(file, MAX_LOG_BYTES)
                file.appendText("$timestamp $line\n")
            }
            // A logger that throws would take down whatever it was reporting on. Swallow.
        }
    }

    companion object {
        const val LOG_FILE_NAME = "retrofork.log"
        const val MAX_LOG_BYTES = 1024L * 1024L
        private const val TAIL_LINES = 400
        private const val FLUSH_TIMEOUT_SECONDS = 5L

        /**
         * Rotates the log once it passes [maxBytes], keeping exactly one previous generation
         * (so ~2x [maxBytes] on disk). Truncating instead would throw away the lines leading up
         * to whatever went wrong, which are usually the ones worth reading.
         *
         * Returns whether a rotation happened.
         */
        fun rotateIfNeeded(
            file: File,
            maxBytes: Long,
        ): Boolean {
            if (file.length() < maxBytes) {
                return false
            }
            val previous = File(file.parentFile, "${file.name}.1")
            previous.delete()
            return file.renameTo(previous)
        }
    }
}
