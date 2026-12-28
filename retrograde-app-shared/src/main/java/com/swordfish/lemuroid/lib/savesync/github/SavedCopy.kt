package com.swordfish.lemuroid.lib.savesync.github

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One entry in a file's history: when it was saved, and on which device. */
data class SavedCopy(
    val commit: String,
    val savedAt: Long,
    /** Null for a change made outside RetroFork. */
    val device: String?,
    /** Whether this copy is an older one someone went back to. */
    val restored: Boolean,
)

/**
 * What a commit says about the files in it.
 *
 * A commit's own date is when it was *sent*, which after a day offline is not when anything was
 * saved. So each file gets a line in the message with the time it was saved and the device it was
 * saved on: `saves/snes/Game.srm | 2026-12-27T17:04:00Z | Phone`. It travels with the commit,
 * and stays readable on github.com.
 */
internal object CommitMessage {
    data class Entry(
        val path: String,
        val savedAt: Long,
        val device: String,
        val restored: Boolean = false,
        /** It was deleted at [savedAt], and is not in the commit. */
        val deleted: Boolean = false,
    )

    fun write(
        device: String,
        entries: List<Entry>,
        /** Lines about other files, from the commit this one replaces. */
        kept: List<String> = emptyList(),
    ): String {
        val first = entries.first().path.substringAfterLast("/")
        val what = if (entries.all { it.deleted }) "deleted $first" else first
        val title = if (entries.size == 1) "$device: $what" else "$device: $what and ${entries.size - 1} more"
        val lines =
            entries.map {
                val note = if (it.deleted) DELETED else RESTORED.takeIf { _ -> it.restored }
                listOfNotNull(it.path, formatTime(it.savedAt), it.device, note).joinToString(SEPARATOR)
            }
        return "$title\n\n${(lines + kept).joinToString("\n")}\n"
    }

    /** The lines of [message] about files other than [paths]. */
    fun linesWithout(
        paths: Set<String>,
        message: String,
    ): List<String> = message.lines().filter { SEPARATOR in it && it.substringBefore(SEPARATOR) !in paths }

    /** The files [message] says were deleted. */
    fun deletedIn(message: String): Set<String> =
        message.lines().map { it.split(SEPARATOR) }.filter { it.getOrNull(3) == DELETED }.map { it.first() }.toSet()

    fun read(
        path: String,
        commit: GitHubClient.Commit,
    ): SavedCopy {
        val parts =
            commit.message.lines()
                .firstOrNull { it.startsWith(path + SEPARATOR) }
                ?.removePrefix(path + SEPARATOR)
                ?.split(SEPARATOR)
                .orEmpty()

        return SavedCopy(
            commit = commit.sha,
            savedAt = parts.getOrNull(0)?.let { parseTime(it) } ?: parseTime(commit.date) ?: 0L,
            device = parts.getOrNull(1),
            restored = parts.getOrNull(2) == RESTORED,
        )
    }

    /** The name goes in the messages, where a separator or a new line would break a line apart. */
    fun cleanDevice(name: String): String = name.replace(Regex("[|\\p{Cntrl}]+"), " ").trim().ifEmpty { "Phone" }

    private fun format() =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    private fun formatTime(time: Long): String = format().format(Date(time))

    private fun parseTime(text: String): Long? = runCatching { format().parse(text)?.time }.getOrNull()

    private const val SEPARATOR = " | "
    private const val RESTORED = "restored"
    private const val DELETED = "deleted"
}
