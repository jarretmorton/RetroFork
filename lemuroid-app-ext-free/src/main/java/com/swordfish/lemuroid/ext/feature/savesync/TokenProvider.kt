package com.swordfish.lemuroid.ext.feature.savesync

/**
 * The only thing [GraphClient] needs from authentication.
 *
 * Kept as an interface so the Graph layer can be tested on the JVM: the real implementation
 * touches SharedPreferences and android.util.Base64, neither of which exists in a unit test.
 */
interface TokenProvider {
    /**
     * A usable access token. [forceRefresh] is set after a 401, when the cached token is known
     * to be stale regardless of its recorded expiry.
     */
    fun accessToken(forceRefresh: Boolean = false): String
}
