package com.swordfish.lemuroid.lib.savesync.github

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import timber.log.Timber
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the access token on this phone and nowhere else.
 *
 * Encrypted with a key that never leaves the phone's Keystore, in the folder Android leaves out of
 * its own backups. Never put it in preferences: those are backed up, and shown in bug reports.
 */
internal class TokenStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "github-token")

    fun load(): String? {
        if (!file.exists()) return null
        return try {
            val (iv, encrypted) = file.readText().split(":").map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(encrypted))
        } catch (e: Exception) {
            // The key is gone, as after moving to a new phone. A new token is the only way on.
            Timber.w("The saved GitHub token cannot be read: %s", e.javaClass.simpleName)
            null
        }
    }

    fun save(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val parts = listOf(cipher.iv, cipher.doFinal(token.toByteArray()))
        file.replaceWith(parts.joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) }.toByteArray())
    }

    fun clear() {
        file.delete()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_NAME, null) as? SecretKey)?.let { return it }

        val specification =
            KeyGenParameterSpec.Builder(KEY_NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            .apply { init(specification) }
            .generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_NAME = "retrofork-github-token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
    }
}
