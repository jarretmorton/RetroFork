package com.swordfish.lemuroid.app.utils.settings

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import com.alorma.compose.settings.storage.base.SettingValueState
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * A boolean preference switch that notices when something *else* writes the preference.
 *
 * [rememberSafePreferenceBooleanSettingState] caches the value in its own `mutableStateOf` and
 * never listens for outside changes, which is fine for a switch that only ever changes by being
 * tapped. It is wrong for one that a Reset button can clear: the preference went to false and the
 * switch stayed on, because nothing told it to look again.
 *
 * The same trap, and the same fix, as `rememberClipOnPadInsetSetting` — the third time a stale
 * cached preference has been mistaken for a write that did not happen.
 */
@Composable
fun liveBooleanPreferenceState(
    id: Int,
    default: Boolean,
): SettingValueState<Boolean> {
    val preferences = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val key = stringResource(id)

    val backing =
        remember(key) {
            mutableStateOf(preferences.getBoolean(key, default))
        }

    DisposableEffect(key) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { changedPreferences, changedKey ->
                // A null key means everything was cleared, which is exactly what a reset does.
                if (changedKey == null || changedKey == key) {
                    backing.value = changedPreferences.getBoolean(key, default)
                }
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    return remember(backing, key, default) { LiveBooleanState(backing, preferences, key, default) }
}

/** Writes through to the preference; reads come back through the change listener. */
private class LiveBooleanState(
    private val backing: MutableState<Boolean>,
    private val preferences: SharedPreferences,
    private val key: String,
    private val defaultValue: Boolean,
) : SettingValueState<Boolean> {
    override var value: Boolean
        get() = backing.value
        set(value) {
            backing.value = value
            preferences.edit { putBoolean(key, value) }
        }

    override fun reset() {
        value = defaultValue
    }
}
