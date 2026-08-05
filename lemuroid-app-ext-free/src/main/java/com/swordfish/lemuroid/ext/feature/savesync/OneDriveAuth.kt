package com.swordfish.lemuroid.ext.feature.savesync

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * OAuth2 authorization code flow with PKCE against the `consumers` tenant (personal Microsoft
 * accounts).
 *
 * This replaces MSAL deliberately: MSAL drags in `play-services-fido` and
 * `credentials-play-services-auth`, which would defeat the whole point of the free flavour, plus
 * `display-mask`, which is not even on Maven Central. See docs/status.md for the full reasoning.
 *
 * PKCE means no client secret is needed or stored — the app proves it started the flow by
 * presenting the verifier whose hash it sent up front. That is the correct pattern for a public
 * client like a sideloaded app, where any embedded secret would be readable anyway.
 */
class OneDriveAuth(
    private val appContext: Context,
    private val httpClient: OkHttpClient,
    private val clientId: String,
    private val redirectUri: String,
    private val authorizeEndpoint: String = AUTHORIZE_ENDPOINT,
    private val tokenEndpoint: String = TOKEN_ENDPOINT,
) : TokenProvider {
    class NotSignedInException : Exception("Not signed in to OneDrive")

    private val preferences by lazy { SharedPreferencesHelper.getSharedPreferences(appContext) }

    fun isConfigured(): Boolean = clientId.isNotBlank()

    fun isSignedIn(): Boolean = readRefreshToken() != null

    fun accountName(): String? = preferences.getString(PREF_ACCOUNT, null)

    /** Builds the URL to open in a Custom Tab, and remembers the verifier it is paired with. */
    fun buildAuthorizationRequest(): Uri {
        val verifier = generateCodeVerifier()
        val state = generateCodeVerifier()

        preferences.edit()
            .putString(PREF_CODE_VERIFIER, verifier)
            .putString(PREF_STATE, state)
            .apply()

        // The exact redirect_uri matters: Azure compares it against the registered literal.
        // Logging it turns "invalid_request" from a guessing game into a one-line diagnosis.
        Timber.i("Starting OneDrive sign-in with redirect_uri=%s", redirectUri)

        return Uri.parse(
            authorizeEndpoint.toHttpUrl().newBuilder()
                .addQueryParameter("client_id", clientId)
                .addQueryParameter("response_type", "code")
                .addQueryParameter("redirect_uri", redirectUri)
                .addQueryParameter("response_mode", "query")
                .addQueryParameter("scope", SCOPES)
                .addQueryParameter("code_challenge", codeChallengeOf(verifier))
                .addQueryParameter("code_challenge_method", "S256")
                .addQueryParameter("state", state)
                .build()
                .toString(),
        )
    }

    enum class RedirectResult {
        SIGNED_IN,
        FAILED,

        /**
         * The redirect belongs to an authorization this app is no longer waiting on — typically
         * an older browser tab from a previous tap, since each attempt regenerates the state.
         * Deliberately distinct from [FAILED]: reporting it would mean telling the user their
         * *current*, still-in-progress sign-in had failed.
         */
        STALE,
    }

    /** Completes the flow from the redirect the browser sent back. */
    fun handleRedirect(redirect: Uri): RedirectResult {
        val expectedState = preferences.getString(PREF_STATE, null)
        val actualState = redirect.getQueryParameter("state")

        if (expectedState == null || expectedState != actualState) {
            Timber.i("Ignoring a OneDrive redirect from a superseded sign-in attempt")
            return RedirectResult.STALE
        }

        redirect.getQueryParameter("error")?.let { error ->
            val description = redirect.getQueryParameter("error_description")
            Timber.w("OneDrive sign-in failed: %s (%s)", error, description)
            return RedirectResult.FAILED
        }

        val code = redirect.getQueryParameter("code") ?: return RedirectResult.FAILED
        val verifier = preferences.getString(PREF_CODE_VERIFIER, null) ?: return RedirectResult.FAILED

        val signedIn =
            runCatching { redeemAuthorizationCode(code, verifier) }
                .onFailure { Timber.e(it, "Could not redeem the OneDrive authorization code") }
                .getOrDefault(false)

        return if (signedIn) RedirectResult.SIGNED_IN else RedirectResult.FAILED
    }

    fun signOut() {
        preferences.edit()
            .remove(PREF_REFRESH_TOKEN)
            .remove(PREF_ACCESS_TOKEN)
            .remove(PREF_ACCESS_TOKEN_EXPIRY)
            .remove(PREF_ACCOUNT)
            .apply()
    }

    /**
     * A usable access token, refreshing when it is missing or close to expiry. Blocking: callers
     * are already on a background thread.
     */
    @Synchronized
    override fun accessToken(forceRefresh: Boolean): String {
        val cached = preferences.getString(PREF_ACCESS_TOKEN, null)
        val expiry = preferences.getLong(PREF_ACCESS_TOKEN_EXPIRY, 0L)

        if (!forceRefresh && cached != null && System.currentTimeMillis() < expiry - EXPIRY_MARGIN_MS) {
            return cached
        }

        val refreshToken = readRefreshToken() ?: throw NotSignedInException()

        val body =
            FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("scope", SCOPES)
                .build()

        val response = postToken(body)
        return response.getString("access_token")
    }

    private fun redeemAuthorizationCode(
        code: String,
        verifier: String,
    ): Boolean {
        val body =
            FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", redirectUri)
                .add("code_verifier", verifier)
                .add("scope", SCOPES)
                .build()

        postToken(body)

        preferences.edit()
            .remove(PREF_CODE_VERIFIER)
            .remove(PREF_STATE)
            .apply()

        return isSignedIn()
    }

    /** Posts to the token endpoint and persists whatever came back. */
    private fun postToken(body: FormBody): JSONObject {
        val request =
            Request.Builder()
                .url(tokenEndpoint)
                .post(body)
                .build()

        httpClient.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                // A refresh token can be revoked from the Microsoft account page, in which case
                // it will never work again — drop it so the UI shows "not signed in" rather than
                // retrying forever.
                if (response.code == HTTP_BAD_REQUEST) {
                    Timber.w("Token request rejected, clearing stored credentials")
                    signOut()
                }
                throw IllegalStateException("Token request failed: ${response.code}")
            }

            val json = JSONObject(payload)
            persistTokens(json)
            return json
        }
    }

    private fun persistTokens(json: JSONObject) {
        val editor = preferences.edit()

        json.optString("access_token").takeIf { it.isNotBlank() }?.let {
            editor.putString(PREF_ACCESS_TOKEN, it)
        }

        // expires_in is seconds from now.
        json.optLong("expires_in", 0L).takeIf { it > 0 }?.let {
            editor.putLong(PREF_ACCESS_TOKEN_EXPIRY, System.currentTimeMillis() + it * 1000L)
        }

        // Microsoft rotates refresh tokens: each response may carry a new one, and the old one
        // stops working. Losing this write means silent sign-out later.
        json.optString("refresh_token").takeIf { it.isNotBlank() }?.let {
            editor.putString(PREF_REFRESH_TOKEN, it)
        }

        json.optString("id_token").takeIf { it.isNotBlank() }?.let { idToken ->
            usernameFromIdToken(idToken)?.let { editor.putString(PREF_ACCOUNT, it) }
        }

        editor.apply()
    }

    /**
     * Pulls a display name out of the id_token purely to show "signed in as ...". The token is
     * not verified because it is never trusted for anything — it came straight from the token
     * endpoint over TLS and is used only as a label.
     */
    private fun usernameFromIdToken(idToken: String): String? {
        return runCatching {
            val payload = idToken.split(".")[1]
            val decoded = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            val json = JSONObject(String(decoded, Charsets.UTF_8))
            json.optString("preferred_username").takeIf { it.isNotBlank() }
                ?: json.optString("email").takeIf { it.isNotBlank() }
                ?: json.optString("name").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun readRefreshToken(): String? =
        preferences.getString(PREF_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(CODE_VERIFIER_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun codeChallengeOf(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        const val AUTHORIZE_ENDPOINT = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize"
        const val TOKEN_ENDPOINT = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"

        /** offline_access is what yields the refresh token background syncs depend on. */
        const val SCOPES = "Files.ReadWrite offline_access openid profile"

        private const val PREF_REFRESH_TOKEN = "retrofork_onedrive_refresh_token"
        private const val PREF_ACCESS_TOKEN = "retrofork_onedrive_access_token"
        private const val PREF_ACCESS_TOKEN_EXPIRY = "retrofork_onedrive_access_token_expiry"
        private const val PREF_ACCOUNT = "retrofork_onedrive_account"
        private const val PREF_CODE_VERIFIER = "retrofork_onedrive_code_verifier"
        private const val PREF_STATE = "retrofork_onedrive_state"

        /**
         * The keys that decide whether this account counts as connected, for callers that want to
         * watch the connection rather than poll it. The two in-flight ones are deliberately absent:
         * they change in the middle of a sign-in that has not succeeded yet.
         */
        val CONFIGURATION_KEYS = setOf(PREF_REFRESH_TOKEN, PREF_ACCOUNT)

        private const val CODE_VERIFIER_BYTES = 64
        private const val EXPIRY_MARGIN_MS = 60_000L
        private const val HTTP_BAD_REQUEST = 400
    }
}
