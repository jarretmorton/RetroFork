package com.swordfish.lemuroid.lib.savesync.github

import java.security.MessageDigest

/**
 * The name git gives a file's content, computed here so a file can be compared with the repo
 * without downloading anything.
 */
object GitHash {
    fun ofBlob(content: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${content.size}\u0000".toByteArray())
        digest.update(content)
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
