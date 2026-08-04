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
         * Follow the phone.
         *
         * Was `DARK` when this shipped, to avoid repainting the app on upgrade for anyone who had
         * not asked for it. Once the light theme had been seen and judged on a real phone, the
         * conventional default became the right one.
         */
        val DEFAULT = SYSTEM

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

/**
 * Whether to hand the palette over to Android's wallpaper-derived colours.
 *
 * Off by default: the app has its own amber, and that is the point of having drawn one. On
 * Android 11 and below there is nothing to derive from, so the switch has no effect there.
 */
@Composable
fun rememberDynamicColour(): MutableState<Boolean> {
    val preferences = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val key = stringResource(R.string.pref_key_dynamic_colour)

    val backing = remember(key) { mutableStateOf(preferences.getBoolean(key, false)) }

    DisposableEffect(key) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { changed, changedKey ->
                if (changedKey == key) {
                    backing.value = changed.getBoolean(key, false)
                }
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    return remember(backing, key) { StoredBoolean(backing, preferences, key) }
}

/** Writes through to the preference; reads come back through the change listener. */
private class StoredBoolean(
    private val backing: MutableState<Boolean>,
    private val preferences: SharedPreferences,
    private val key: String,
) : MutableState<Boolean> by backing {
    override var value: Boolean
        get() = backing.value
        set(value) {
            backing.value = value
            preferences.edit { putBoolean(key, value) }
        }

    override fun component1(): Boolean = value

    override fun component2(): (Boolean) -> Unit = { value = it }
}
