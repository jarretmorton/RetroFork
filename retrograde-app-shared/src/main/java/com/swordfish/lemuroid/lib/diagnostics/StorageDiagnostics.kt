package com.swordfish.lemuroid.lib.diagnostics

import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import java.io.File

/**
 * A plain-language answer to "where is my data actually living, and did the migration do
 * anything?".
 *
 * This exists because the legacy directories sit under `Android/data/<package>/`, which modern
 * Android will not let the Files app browse — so without this the only way to inspect them is to
 * plug the phone into a computer, which is precisely what this project is built to avoid. The
 * app can always read its own private directory, so it reports on itself instead.
 */
object StorageDiagnostics {
    fun describe(directoriesManager: DirectoriesManager): String {
        val root = directoriesManager.getEmulationDirectory()
        val marker = File(root, ".retrofork-migrated")

        val legacySaves = directoriesManager.getLegacySavesDirectory()
        val legacyStates = directoriesManager.getLegacyStatesDirectory()

        return buildString {
            appendLine("All Files access: ${directoriesManager.hasVisibleStorageAccess()}")
            appendLine("Emulation root:   ${root.absolutePath}")
            appendLine("Visible in Files: ${!root.absolutePath.contains("/Android/data/")}")
            appendLine("Migration marker: ${if (marker.exists()) "present" else "absent"}")
            appendLine()
            appendLine("Current tree:")
            appendLine(describeTree("  saves", directoriesManager.getSavesDirectory()))
            appendLine(describeTree("  states", directoriesManager.getStatesDirectory()))
            appendLine()
            appendLine("Pre-RetroFork locations (should be empty once migrated):")
            appendLine(describeTree("  legacy saves", legacySaves))
            append(describeTree("  legacy states", legacyStates))
        }
    }

    private fun describeTree(
        label: String,
        directory: File,
    ): String {
        if (!directory.isDirectory) {
            return "$label: (no directory)"
        }
        val files =
            runCatching {
                directory.walkTopDown().filter { it.isFile }.toList()
            }.getOrElse { return "$label: (unreadable: ${it.message})" }

        if (files.isEmpty()) {
            return "$label: empty"
        }

        // Names matter more than counts when something has gone to the wrong place.
        val names =
            files
                .take(MAX_LISTED_FILES)
                .joinToString("\n") { "      ${it.toRelativeString(directory)} (${it.length()} B)" }
        val overflow = (files.size - MAX_LISTED_FILES).coerceAtLeast(0)

        return buildString {
            appendLine("$label: ${files.size} file(s)")
            append(names)
            if (overflow > 0) {
                append("\n      … and $overflow more")
            }
        }
    }

    private const val MAX_LISTED_FILES = 20
}
