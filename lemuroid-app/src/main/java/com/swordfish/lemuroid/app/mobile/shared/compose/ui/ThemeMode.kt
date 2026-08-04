package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * Light, dark, or whatever the phone is doing.
 *
 * Deliberately independent of the launcher icon. They look related, but one is a property of the
 * home screen and the other of the app, and tying them together would mean you could not have a
 * light icon on a dark app — which is a combination someone might reasonably want.
 */
enum class ThemeMode(val stored: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        /**
         * Dark, because that is what the app has always been.
         *
         * `SYSTEM` would be the conventional platform default, but choosing it here would silently
         * change how the app looks on upgrade for anyone whose phone is in light mode. A default
         * should not repaint an app nobody asked to repaint; the setting is one tap away.
         */
        val DEFAULT = DARK

        fun parse(value: String?): ThemeMode = entries.firstOrNull { it.stored == value } ?: DEFAULT
    }
}

/**
 * The stored theme, live in both directions.
 *
 * Same reasoning as the clip-on inset: the shared preference helpers cache a private copy and
 * never listen, so the picker and the theme would each hold their own idea of the value and the
 * app would not repaint until something rebuilt it. A change listener is what makes the whole app
 * recompose the moment the setting is touched — and these preferences are Harmony-backed, so the
 * game process sees it too.
 */
@Composable
fun rememberThemeMode(): MutableState<ThemeMode> {
    val preferences = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val key = stringResource(R.string.pref_key_theme_mode)

    val backing =
        remember(key) {
            mutableStateOf(ThemeMode.parse(preferences.getString(key, null)))
        }

    DisposableEffect(key) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { changed, changedKey ->
                if (changedKey == key) {
                    backing.value = ThemeMode.parse(changed.getString(key, null))
                }
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    return remember(backing, key) { StoredThemeMode(backing, preferences, key) }
}

/** Writes through to the preference; reads come back through the change listener. */
private class StoredThemeMode(
    private val backing: MutableState<ThemeMode>,
    private val preferences: SharedPreferences,
    private val key: String,
) : MutableState<ThemeMode> by backing {
    override var value: ThemeMode
        get() = backing.value
        set(value) {
            backing.value = value
            preferences.edit { putString(key, value.stored) }
        }

    override fun component1(): ThemeMode = value

    override fun component2(): (ThemeMode) -> Unit = { value = it }
}
