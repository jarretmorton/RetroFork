package com.swordfish.lemuroid.app.mobile.feature.settings.general

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.lib.library.SystemID
import timber.log.Timber

private const val LEMUROID_URL = "https://github.com/Swordfish90/Lemuroid"
private const val SOURCE_URL = "https://github.com/jarretmorton/RetroFork"
private const val LICENSE_URL = "$SOURCE_URL/blob/main/COPYING"

/** The last thing in Settings, folded until it is tapped. */
@Composable
internal fun AboutSettings(initiallyOpen: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    val description = stringResource(if (open) R.string.about_open else R.string.about_closed)

    LemuroidCardSettingsGroup(modifier = Modifier.semantics { stateDescription = description }) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_category_about)) },
            action = {
                Icon(
                    imageVector =
                        if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.padding(16.dp),
                )
            },
            onClick = { open = !open },
        )
        AnimatedVisibility(visible = open) {
            AboutContent()
        }
    }
}

@Composable
private fun AboutContent() {
    Column {
        Divider()
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            val name = stringResource(R.string.lemuroid_name)
            val version = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)
            Text(text = "$name $version", style = MaterialTheme.typography.titleMedium)
            AboutText(stringResource(R.string.about_summary))

            AboutHeading(stringResource(R.string.about_adding_games))
            AboutText(stringResource(R.string.about_adding_games_folder))
            AboutText(
                stringResource(
                    R.string.about_adding_games_missing,
                    SystemID.entries.joinToString(", ") { it.dbname },
                ),
            )

            AboutHeading(stringResource(R.string.about_credits))
            AboutText(stringResource(R.string.about_credits_lemuroid))
            AboutText(stringResource(R.string.about_credits_license))
            AboutLink(stringResource(R.string.about_link_lemuroid), LEMUROID_URL)
            AboutLink(stringResource(R.string.about_link_license), LICENSE_URL)
            AboutLink(stringResource(R.string.about_link_source), SOURCE_URL)
        }
    }
}

@Composable
private fun AboutHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun AboutText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** A line of its own rather than a word in the text, so a controller can reach it. */
@Composable
private fun AboutLink(
    text: String,
    url: String,
) {
    val uriHandler = LocalUriHandler.current

    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
        modifier =
            Modifier
                .clickable(role = Role.Button) {
                    runCatching { uriHandler.openUri(url) }
                        .onFailure { Timber.w(it, "Nothing on this device opens %s", url) }
                }
                .heightIn(min = 44.dp)
                .wrapContentHeight(),
    )
}
