package com.swordfish.lemuroid.app.shared.startup

import android.content.Context
import androidx.startup.Initializer
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.app.utils.android.isMainProcess
import com.swordfish.lemuroid.lib.diagnostics.RetroForkCrashHandler
import com.swordfish.lemuroid.lib.diagnostics.RetroForkLogger
import com.swordfish.lemuroid.lib.diagnostics.StorageDiagnostics
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import timber.log.Timber

/**
 * Installs the file logger and the crash handler as early as possible.
 *
 * Deliberately a dependency of *both* process initializers: the emulator runs in its own
 * process, so a crash there would otherwise go unrecorded — and that is exactly the crash
 * hardest to diagnose without adb.
 */
class DiagnosticsInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        val appContext = context.applicationContext
        val directoriesManager = DirectoriesManager(appContext)

        val logger =
            runCatching {
                RetroForkLogger(directoriesManager, BuildConfig.VERSION_NAME).also { it.start() }
            }.onFailure {
                // Never let diagnostics stop the app from starting.
                Timber.w(it, "Could not start the file logger")
            }.getOrNull()

        RetroForkDiagnostics.logger = logger

        runCatching {
            RetroForkCrashHandler.install(directoriesManager, BuildConfig.VERSION_NAME, logger)
        }

        val isMainProcess = appContext.isMainProcess()

        Timber.i(
            "RetroFork build %s starting (%s process)",
            BuildConfig.VERSION_NAME,
            if (isMainProcess) "main" else "game",
        )

        // Only from the main process: the game process starts for every launch and this would
        // just repeat itself through the log.
        if (isMainProcess) {
            runCatching {
                Timber.i("Storage report:\n%s", StorageDiagnostics.describe(directoriesManager))
            }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> {
        return emptyList()
    }
}

/** Process-wide handle so the Diagnostics screen can read and share the log. */
object RetroForkDiagnostics {
    @Volatile
    var logger: RetroForkLogger? = null
}
