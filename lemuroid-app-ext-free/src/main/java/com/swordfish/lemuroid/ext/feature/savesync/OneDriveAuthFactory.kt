package com.swordfish.lemuroid.ext.feature.savesync

import android.content.Context
import com.swordfish.lemuroid.ext.BuildConfig
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Single place that knows the client id and redirect URI, both injected at build time from the
 * `MSAL_CLIENT_ID` Actions secret and the app's signing certificate — never committed.
 *
 * The redirect is the `msauth://<package>/<signature hash>` form Azure generated when the Android
 * platform was registered. The app owns the matching intent filter, so it works without MSAL.
 */
object OneDriveAuthFactory {
    @Volatile
    private var cachedAuth: OneDriveAuth? = null

    @Volatile
    private var cachedClient: OkHttpClient? = null

    fun httpClient(): OkHttpClient =
        cachedClient ?: synchronized(this) {
            cachedClient ?: OkHttpClient.Builder()
                // Uploads of large save states over a phone connection need room to breathe.
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build()
                .also { cachedClient = it }
        }

    fun create(context: Context): OneDriveAuth {
        val appContext = context.applicationContext
        return cachedAuth ?: synchronized(this) {
            cachedAuth ?: OneDriveAuth(
                appContext = appContext,
                httpClient = httpClient(),
                clientId = BuildConfig.ONEDRIVE_CLIENT_ID,
                redirectUri = redirectUri(appContext),
            ).also { cachedAuth = it }
        }
    }

    fun redirectUri(context: Context): String =
        "msauth://${context.packageName}/${BuildConfig.ONEDRIVE_SIGNATURE_HASH}"
}
