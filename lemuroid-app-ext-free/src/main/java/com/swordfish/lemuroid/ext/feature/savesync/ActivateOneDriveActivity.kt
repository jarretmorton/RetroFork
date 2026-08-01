package com.swordfish.lemuroid.ext.feature.savesync

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import com.swordfish.lemuroid.ext.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Drives interactive OneDrive sign-in, and handles both halves of it:
 *
 * 1. Launched from settings with no data, it opens the Microsoft sign-in page in a Custom Tab.
 * 2. The browser redirects back to `msauth://...`, which this same activity receives (see the
 *    intent filter in the manifest) and redeems for tokens.
 *
 * `singleTask` matters: it means the redirect lands on the existing instance rather than stacking
 * a second copy behind the browser.
 */
class ActivateOneDriveActivity : Activity() {
    private val auth by lazy { OneDriveAuthFactory.create(this) }

    /** Instance state, not global: a cancelled sign-in must not poison the next attempt. */
    private var authorizationStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!auth.isConfigured()) {
            // No client id was baked in, so sign-in cannot work. Say so rather than opening a
            // browser that would fail with an opaque Microsoft error.
            Toast.makeText(this, R.string.onedrive_not_available, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        if (auth.isSignedIn()) {
            signOutAndFinish()
            return
        }

        startAuthorization()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent?.data?.let { completeAuthorization(it) }
    }

    override fun onResume() {
        super.onResume()

        val redirect = intent?.data
        if (redirect != null) {
            completeAuthorization(redirect)
        } else if (authorizationStarted) {
            // Back-navigated out of the Custom Tab without completing sign-in.
            finish()
        }
    }

    private fun startAuthorization() {
        val request = auth.buildAuthorizationRequest()
        authorizationStarted = true

        runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(this, request)
        }.onFailure {
            Timber.w(it, "No Custom Tab available, falling back to a plain browser intent")
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, request)) }
                .onFailure { error ->
                    Timber.e(error, "No browser available for OneDrive sign-in")
                    Toast.makeText(this, R.string.onedrive_no_browser, Toast.LENGTH_LONG).show()
                    finish()
                }
        }
    }

    private fun completeAuthorization(redirect: Uri) {
        // Clear it so a configuration change does not redeem the same code twice.
        intent?.data = null

        CoroutineScope(Dispatchers.IO).launch {
            val success = auth.handleRedirect(redirect)

            withContext(Dispatchers.Main) {
                val message =
                    if (success) R.string.onedrive_sign_in_succeeded else R.string.onedrive_sign_in_failed
                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun signOutAndFinish() {
        auth.signOut()
        Toast.makeText(this, R.string.onedrive_signed_out, Toast.LENGTH_LONG).show()
        finish()
    }
}
