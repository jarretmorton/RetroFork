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

    /** Set once the browser has actually been in front of us, so a bare resume is meaningful. */
    private var browserWasShown = false

    /**
     * Set while a redirect is being redeemed for tokens.
     *
     * Without it the resume that immediately follows the redirect saw "browser was shown, we are
     * back, the user must have given up" and finished — while the token exchange was still in
     * flight. The exchange itself survived that, since it runs on its own scope, but the settings
     * screen underneath resumed and re-read the connection state a moment too early, and then sat
     * there greyed out while a "signed in" toast appeared over it.
     */
    private var authorizationCompleting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The redirect can land on a *fresh* instance, not just an existing one. Completing it
        // has to come first, otherwise this would kick off a second authorization and invalidate
        // the very code it was handed.
        intent?.data?.let {
            completeAuthorization(it)
            return
        }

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

    override fun onPause() {
        super.onPause()
        if (authorizationStarted) {
            browserWasShown = true
        }
    }

    override fun onResume() {
        super.onResume()

        val redirect = intent?.data
        if (redirect != null) {
            completeAuthorization(redirect)
            return
        }

        // Only a resume *after* the browser has been in front means the user backed out without
        // finishing. onResume also runs immediately after onCreate, before the Custom Tab is on
        // screen, and finishing there would tear this activity down mid-flow. A resume that lands
        // while a redirect is being redeemed is not a give-up either, however much it looks like
        // one from here.
        if (authorizationStarted && browserWasShown && !authorizationCompleting) {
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
        authorizationCompleting = true

        CoroutineScope(Dispatchers.IO).launch {
            val result = auth.handleRedirect(redirect)

            withContext(Dispatchers.Main) {
                when (result) {
                    OneDriveAuth.RedirectResult.SIGNED_IN ->
                        toastAndFinish(R.string.onedrive_sign_in_succeeded)

                    OneDriveAuth.RedirectResult.FAILED ->
                        toastAndFinish(R.string.onedrive_sign_in_failed)

                    // Say nothing: a sign-in the user has already superseded is not news, and
                    // announcing it would look like the attempt they are watching just failed.
                    OneDriveAuth.RedirectResult.STALE -> finish()
                }
            }
        }
    }

    private fun toastAndFinish(messageId: Int) {
        Toast.makeText(applicationContext, messageId, Toast.LENGTH_LONG).show()
        finish()
    }

    private fun signOutAndFinish() {
        auth.signOut()
        Toast.makeText(this, R.string.onedrive_signed_out, Toast.LENGTH_LONG).show()
        finish()
    }
}
