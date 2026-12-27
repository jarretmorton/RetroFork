package com.swordfish.lemuroid.lib.savesync.github

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What each file held when this device and the repo last agreed on it, by path.
 *
 * It is what tells "changed here" from "changed there". Without it only the times are left to go
 * by, and a game rewrites its save with a new time whenever it is closed, changed or not.
 */
interface SyncBase {
    fun load(): Map<String, String>

    fun save(files: Map<String, String>)
}

/** Losing this file is safe: every file is then compared afresh, and nothing is overwritten unkept. */
class FileSyncBase(private val file: File) : SyncBase {
    override fun load(): Map<String, String> =
        runCatching { Json.decodeFromString<Map<String, String>>(file.readText()) }.getOrDefault(emptyMap())

    override fun save(files: Map<String, String>) {
        file.parentFile?.mkdirs()
        file.replaceWith(Json.encodeToString(files).toByteArray())
    }
}

/**
 * Written beside [this] and then renamed over it, so there is never half a save.
 *
 * Not `AtomicFile`, which the rest of the app uses, only because it does not exist in JVM tests.
 */
internal fun File.replaceWith(content: ByteArray) {
    val temporary = File(parentFile, ".$name.sync")
    try {
        temporary.outputStream().use {
            it.write(content)
            it.fd.sync()
        }
        check(temporary.renameTo(this)) { "Could not replace $name" }
    } finally {
        temporary.delete()
    }
}
