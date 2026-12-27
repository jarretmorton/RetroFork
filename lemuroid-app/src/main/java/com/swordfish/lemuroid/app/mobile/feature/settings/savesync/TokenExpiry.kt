package com.swordfish.lemuroid.app.mobile.feature.settings.savesync

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.savesync.github.GitHubSyncSettings
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone
import kotlin.math.absoluteValue

/** [expires] is midnight UTC of a day, so it has to be written in UTC too. */
internal fun formatDay(expires: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(expires))

/** When the token runs out, in the words every app of the family uses. */
@Composable
internal fun tokenExpiryText(expires: Long?): String {
    if (expires == null) return stringResource(R.string.github_token_expiry_unknown)

    val days = GitHubSyncSettings.daysUntil(expires)
    val day = formatDay(expires)
    return when {
        days < 0 -> pluralStringResource(R.plurals.github_token_expired, -days, day, days.absoluteValue)
        days == 0 -> stringResource(R.string.github_token_expires_today, day)
        days <= GitHubSyncSettings.WARNING_DAYS ->
            pluralStringResource(R.plurals.github_token_expires_soon, days, days, day)
        else -> pluralStringResource(R.plurals.github_token_expires_later, days, day, days)
    }
}
